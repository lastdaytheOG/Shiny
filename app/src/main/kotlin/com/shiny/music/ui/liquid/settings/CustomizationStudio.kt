package com.shiny.music.ui.liquid.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.datastore.preferences.core.edit
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.customize.ThemeFade
import com.shiny.music.ui.liquid.customize.ThemeBackdrop
import com.shiny.music.ui.liquid.customize.ThemeCorners
import com.shiny.music.ui.liquid.customize.accentOfHue
import com.shiny.music.ui.liquid.customize.groundOfHue
import com.shiny.music.ui.liquid.customize.hueOf
import com.shiny.music.ui.liquid.customize.pageGround
import com.shiny.music.ui.liquid.customize.AppTheme
import com.shiny.music.ui.liquid.customize.CustomTheme
import com.shiny.music.ui.liquid.customize.LocalUserColors
import com.shiny.music.ui.liquid.customize.ThemeGround
import com.shiny.music.ui.liquid.customize.ThemeLook
import com.shiny.music.ui.liquid.customize.ThemePrefs
import com.shiny.music.ui.liquid.customize.colors
import com.shiny.music.ui.liquid.customize.look
import com.shiny.music.ui.liquid.appearance.Atmosphere
import com.shiny.music.ui.liquid.appearance.SurfaceMaterial
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import com.shiny.music.ui.liquid.player.LyricsFxPrefs
import com.shiny.music.ui.liquid.player.LyricsLayout
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import com.shiny.music.ui.liquid.player.LyricsBackground
import androidx.navigation.NavController
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.constants.LiquidGlassGlobalEnabledKey
import com.shiny.music.constants.SwipeToSongKey
import com.shiny.music.extensions.metadata
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidSearchField
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.AnimationSpeeds
import com.shiny.music.ui.liquid.customize.BlurQuality
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.CustomizePrefs
import com.shiny.music.ui.liquid.customize.DefaultSwipeLeft
import com.shiny.music.ui.liquid.customize.DefaultSwipeRight
import com.shiny.music.ui.liquid.customize.FaithfulPlayerPreview
import com.shiny.music.ui.liquid.customize.HomeLayoutPrefs
import com.shiny.music.ui.liquid.customize.HomePart
import com.shiny.music.ui.liquid.customize.HomeStyle
import com.shiny.music.ui.liquid.customize.rememberHomePreviewTracks
import com.shiny.music.ui.liquid.customize.HomeStylePreview
import com.shiny.music.ui.liquid.customize.LocalPreviewArtist
import com.shiny.music.ui.liquid.customize.LocalPreviewArtwork
import com.shiny.music.ui.liquid.customize.LocalPreviewTitle
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.customize.LyricsStyle
import com.shiny.music.ui.liquid.player.LyricsTextFont
import com.shiny.music.ui.liquid.player.rememberLyricsLook
import com.shiny.music.ui.liquid.player.LyricsTextInk
import com.shiny.music.ui.liquid.player.LyricsTextSize
import com.shiny.music.ui.liquid.settings.audio.AudioGlassChipRow
import com.shiny.music.ui.liquid.settings.audio.GlassChipItem
import com.shiny.music.ui.liquid.customize.PlayerStyle
import com.shiny.music.ui.liquid.customize.PlaylistStyle
import com.shiny.music.ui.liquid.customize.PreviewArtwork
import com.shiny.music.ui.liquid.customize.ScaledPlayerViewport
import com.shiny.music.ui.liquid.customize.SongListStyle
import com.shiny.music.ui.liquid.customize.SongSwipeAction
import com.shiny.music.ui.liquid.customize.animationSpeedLabel
import com.shiny.music.ui.liquid.customize.rememberCustomisePreviewSong
import com.shiny.music.ui.liquid.customize.rememberPlayerStyle
import com.shiny.music.ui.liquid.player.styles.ring.BlurEffectCache
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.theme.AppMotion
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val PageMargin = 20.dp
private val PageMaxWidth = 680.dp
private val FrameFill = Color(0xFF232326)
private val Ink = Color.White.copy(alpha = 0.92f)
private val Pill = RoundedCornerShape(50)
private val NavPreviewScreen = Brush.verticalGradient(0f to FrameFill, 0.13f to Color(0xFF545456))
private val NavPreviewLip = Color(0xFF414143)
private val NavPreviewIcon = Color(0xFFD9D9D9)

private val SwipeSubtitleStyle = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 13.sp)

private enum class CustomiseSection(val title: String, val words: String) {
    Theme("Themes", "theme themes amoled black liquid glass minimal futuristic custom colours colors background accent material"),
    Rounding("Cover rounding", "cover rounding corner radius square rounded art"),
    Playlist("Playlist styles", "playlist styles flow classic minimal header"),
    Player("Player styles", "player styles shiny turntable poster timeline lyrics video bedside clock editor customize"),
    Home("Home styles", "home styles minimal poster hop in showcase quick play shortcuts custom home screen sections shelves show hide liked songs downloads on this device recently added recently played most played frequently listened recommendations because you like more like because you listen to new from your artists try something new community jump back in history listening history artists playlists forget youtube hits"),
    SongList("Song lists", "song lists songs recently added liked history downloaded stack carousel posters cards records spiral ribbon pills 3d pinch fan list rows"),
    Blur("Blur", "blur glass frosted progressive flat quality low high strength px"),
    ElementBlur("Element blur", "element blur lyrics lines cover zoom titles menus page swipes"),
    LockScreen("Lock Screen", "lock screen lockscreen clock glass cover vinyl lyrics minimal wallpaper photo date"),
    Animation("Animations", "animation speed motion transitions off faster slower"),
    Lyrics("Lyrics", "lyrics single line cards spring breathing syllable parallax duet singer voice colour tap word seek bar lock screen widget text size font animation style shiny rise calm plain glow wave"),
    TopBar("Player status bar", "top bar status bar player clock battery icons hide"),
    BottomBar("Player navigation bar", "bottom bar navigation bar nav buttons gesture handle back home recents player hide"),
    Gesture("Gestures", "gesture swipe left right slide songs player close down");

    fun matches(query: String): Boolean {
        val words = query.trim().lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val haystack = (this.words + " " + title).lowercase()
        return words.all { it in haystack }
    }
}

private val CustomiseSectionGroups = listOf(
    "Look" to listOf(CustomiseSection.Theme),
    "Layouts" to listOf(CustomiseSection.Player, CustomiseSection.LockScreen, CustomiseSection.Home, CustomiseSection.Playlist, CustomiseSection.SongList),
    "Artwork & effects" to listOf(CustomiseSection.Rounding, CustomiseSection.Blur, CustomiseSection.ElementBlur),
    "Motion" to listOf(CustomiseSection.Animation, CustomiseSection.Lyrics),
    "Controls" to listOf(CustomiseSection.Gesture, CustomiseSection.TopBar, CustomiseSection.BottomBar),
)

@Composable
fun CustomizeStudioScreen(navController: NavController) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<CustomiseSection?>(null) }
    val indexState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val metadata = LocalPlayerConnection.current?.mediaMetadata?.collectAsState()?.value
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    BackHandler(enabled = selected != null) { selected = null }
    CompositionLocalProvider(
        LocalPreviewArtwork provides metadata?.thumbnailUrl,
        LocalPreviewTitle provides (metadata?.title?.takeIf { it.isNotBlank() } ?: "Shiny Music"),
        LocalPreviewArtist provides metadata?.artists?.joinToString { it.name }.orEmpty(),
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                val direction = if (targetState == null) -1 else 1
                if (instant) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(tween(180)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { direction * it / 8 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -direction * it / 14 })
                }.using(null)
            },
            label = "customisePage",
        ) { section ->
            if (section == null) {
                LargeTitlePage(
                    title = "Customise",
                    state = indexState,
                    navigationButton = { LiquidBackButton(onClick = { navController.navigateUp() }) },
                ) {
                    item("index") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            CustomiseIndex(query, { query = it }) {
                                focus.clearFocus()
                                if (it == CustomiseSection.Player) {
                                    navController.navigate("settings/customize/player") { launchSingleTop = true }
                                } else if (it == CustomiseSection.LockScreen) {
                                    navController.navigate("settings/lockscreen") { launchSingleTop = true }
                                } else {
                                    selected = it
                                }
                            }
                        }
                    }
                }
            } else {
                LargeTitlePage(
                    title = section.title,
                    navigationButton = { LiquidBackButton(onClick = { selected = null }) },
                ) {
                    item(section.name) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Column(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().padding(horizontal = PageMargin, vertical = 16.dp)) {
                                CustomiseSectionContent(section)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomiseIndex(query: String, onQueryChange: (String) -> Unit, onSelect: (CustomiseSection) -> Unit) {
    val colors = Liquid.colors
    val player by rememberPlayerStyle()
    val glass by rememberPreference(LiquidGlassGlobalEnabledKey, true)
    val lockScreen by rememberPreference(com.shiny.music.ui.liquid.lockscreen.LockScreenPrefs.Enabled, false)
    val status by rememberPreference(CustomizePrefs.PlayerStatusBar, true)
    val navigation by rememberPreference(CustomizePrefs.PlayerNavBar, true)
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val groups = remember(query) {
        CustomiseSectionGroups.map { (title, entries) -> title to entries.filter { it.matches(query) } }
            .filter { it.second.isNotEmpty() }
    }
    Column(Modifier.widthIn(max = PageMaxWidth).fillMaxWidth().padding(bottom = 24.dp)) {
        LiquidSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "Search customisation",
            modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 10.dp),
        )
        if (query.isBlank()) {
            PlayerStyleFeature(player) { onSelect(CustomiseSection.Player) }
        }
        if (groups.isEmpty()) {
            Text("No matching options", style = LiquidTypography.body, color = colors.secondaryLabel, modifier = Modifier.padding(PageMargin))
        }
        groups.forEach { (title, entries) ->
            if (query.isBlank()) {
                Text(title, style = LiquidTypography.title3, color = colors.label,
                    modifier = Modifier.padding(start = PageMargin, top = 24.dp, bottom = 4.dp).semantics { heading() })
            }
            entries.forEach { section ->
                if (section != CustomiseSection.Player || query.isNotBlank()) {
                    val value = when (section) {
                        CustomiseSection.Theme -> CustomizeLook.theme.title
                        CustomiseSection.Player -> player.title
                        CustomiseSection.LockScreen -> if (lockScreen) "On" else "Off"
                        CustomiseSection.Home -> CustomizeLook.homeStyle.title
                        CustomiseSection.Playlist -> CustomizeLook.playlistStyle.title
                        CustomiseSection.SongList -> CustomizeLook.songListStyle.title
                        CustomiseSection.Rounding -> "${(CustomizeLook.coverScale / (CustomizeLook.themeLook?.corners ?: 1f) * CustomizePrefs.CoverRoundingDefault).roundToInt()} px"
                        CustomiseSection.Blur -> if (glass && blurSupported && !CustomizeLook.themeIsSolid) "${(CustomizeLook.blurScale * CustomizePrefs.BlurStrengthDefault).roundToInt()} px" else "Off"
                        CustomiseSection.ElementBlur -> if (blurSupported && CustomizeLook.elementBlur) "On" else "Off"
                        CustomiseSection.Animation -> if (CustomizeLook.animations) animationSpeedLabel(CustomizeLook.speed) else "Off"
                        CustomiseSection.Lyrics -> CustomizeLook.lyricsStyle.title
                        CustomiseSection.TopBar -> if (status) "On" else "Off"
                        CustomiseSection.BottomBar -> if (navigation) "On" else "Off"
                        CustomiseSection.Gesture -> null
                    }
                    SettingsNavRow(title = section.title, value = value, divider = false, onClick = { onSelect(section) })
                }
            }
        }
    }
}

@Composable
private fun PlayerStyleFeature(style: PlayerStyle, onClick: () -> Unit) {
    val song = rememberCustomisePreviewSong()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    val tone by animateColorAsState(song.tones.light, if (rememberReducedMotion() || !CustomizeLook.animations) snap() else tween(240), label = "playerTint")
    Row(
        Modifier.padding(horizontal = PageMargin).padding(top = 6.dp)
            .fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF171719), androidx.compose.ui.graphics.lerp(Color.Black, tone, 0.76f))))
            .clickable(interaction, rememberRowHighlight(), role = Role.Button, onClick = onClick)
            .padding(start = 20.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 20.dp)) {
            Text("Player styles", style = LiquidTypography.subheadline, color = Color.White.copy(alpha = 0.78f))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, end = 8.dp)) {
                Text(style.title, style = LiquidTypography.title1, color = Color.White, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.ChevronRight, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Box(Modifier.padding(top = 18.dp).size(98.dp, 134.dp).clearAndSetSemantics { }) {
            ScaledPlayerViewport(Modifier.offset(y = 31.dp).requiredSize(98.dp, 196.dp).clip(RoundedCornerShape(14.dp))) {
                FaithfulPlayerPreview(style, song)
            }
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClick() } })
        }
    }
}

@Composable
private fun CustomiseSectionContent(section: CustomiseSection) {
    val pagerBleed = Modifier.bleedHorizontally(PageMargin)
    when (section) {
        CustomiseSection.Theme -> ThemeSection(pagerBleed)
        CustomiseSection.Rounding -> {
            val (rounding, setRounding) = rememberPreference(CustomizePrefs.CoverRounding, CustomizePrefs.CoverRoundingDefault)
            CoverRoundingSection(rounding, setRounding)
        }
        CustomiseSection.Playlist -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.PlaylistStyle, PlaylistStyle.Classic)
            val tracks = rememberHomePreviewTracks()
            StylePagerSection(PlaylistStyle.entries, style, { it.title }, setStyle, pagerBleed, phone = true) {
                com.shiny.music.ui.liquid.customize.PlaylistStylePreview(it, tracks)
            }
        }
        CustomiseSection.Player, CustomiseSection.LockScreen -> Unit
        CustomiseSection.Home -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.HomeStyle, HomeStyle.Hero)
            var viewing by remember { mutableStateOf(style) }
            val tracks = rememberHomePreviewTracks()
            Column {
                StylePagerSection(HomeStyle.entries, style, { it.title }, setStyle, pagerBleed, phone = true, onPage = { viewing = it }) {
                    HomeStylePreview(it, tracks)
                }
                Spacer(Modifier.height(8.dp))
                HomeScreenSection(viewing, inUse = viewing == style)
            }
        }
        CustomiseSection.SongList -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.SongListStyle, SongListStyle.List)
            StylePagerSection(SongListStyle.entries, style, { it.title }, setStyle, pagerBleed) {
                SongListStylePreview(it)
            }
        }
        CustomiseSection.Blur -> BlurSection()
        CustomiseSection.ElementBlur -> ElementBlurSection()
        CustomiseSection.Animation -> AnimationSection()
        CustomiseSection.Lyrics -> {
            val (style, setStyle) = rememberEnumPreference(CustomizePrefs.LyricsStyle, LyricsStyle.Shiny)
            StylePagerSection(LyricsStyle.entries, style, { it.title }, setStyle, pagerBleed) {
                LyricsLivePreview(it)
            }
            LyricsTextOptions()
            LyricsEffectOptions()
        }
        CustomiseSection.TopBar -> {
            val (on, setOn) = rememberPreference(CustomizePrefs.PlayerStatusBar, true)
            EffectPreview("Show clock and status icons", on, setOn) { StatusBarPreview(on) }
        }
        CustomiseSection.BottomBar -> {
            val (on, setOn) = rememberPreference(CustomizePrefs.PlayerNavBar, true)
            EffectPreview("Show Android navigation controls", on, setOn) { NavBarPreview(on) }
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
private fun ThemeSection(pagerModifier: Modifier) {
    val (theme, setTheme) = rememberEnumPreference(ThemePrefs.Theme, AppTheme.Shiny)
    val stored = CustomizeLook.customTheme
    var draft by remember { mutableStateOf<CustomTheme?>(null) }
    LaunchedEffect(stored) { draft = null }
    val custom = draft ?: stored
    val tracks = rememberHomePreviewTracks()
    val activity = androidx.activity.compose.LocalActivity.current
    Column(Modifier.fillMaxWidth()) {
        StylePagerSection(
            AppTheme.entries, theme, { it.title }, { next -> ThemeFade.run(activity) { setTheme(next) } }, pagerModifier, phone = true,
        ) {
            ThemePreview(it.look(custom), tracks)
        }
        AnimatedVisibility(theme == AppTheme.Custom) { CustomThemeEditor(custom, onDraft = { draft = it }) }
    }
}

private suspend fun android.content.Context.writeCustomTheme(theme: CustomTheme) {
    dataStore.edit {
        it[ThemePrefs.CustomAccent] = theme.accent
        it[ThemePrefs.CustomGround] = theme.ground.name
        it[ThemePrefs.CustomMaterial] = theme.material.name
        it[ThemePrefs.CustomAtmosphere] = theme.atmosphere.name
        it[ThemePrefs.CustomGroundColor] = theme.groundColor
        it[ThemePrefs.CustomBackdrop] = theme.backdrop.name
        it[ThemePrefs.CustomCorners] = theme.corners.name
    }
}

@Composable
private fun CustomThemeEditor(custom: CustomTheme, onDraft: (CustomTheme) -> Unit) {
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val scope = rememberCoroutineScope()
    val (savedText, setSaved) = rememberPreference(ThemePrefs.Saved, "")
    val saved = remember(savedText) { CustomTheme.decodeAll(savedText) }
    fun store(list: List<CustomTheme>) = setSaved(list.joinToString("\n") { it.encode() })
    fun use(theme: CustomTheme) {
        ThemeFade.run(activity) { scope.launch { context.writeCustomTheme(theme) } }
    }
    val kept = custom in saved
    Column(Modifier.bleedHorizontally(PageMargin)) {
        SettingsSection("My themes") {
            if (saved.isNotEmpty()) SwatchRow {
                saved.forEachIndexed { index, theme ->
                    SavedThemeTile(theme, "Saved theme ${index + 1}", selected = theme == custom) { use(theme) }
                }
            }
            SettingsRow(
                title = if (kept) "Remove this theme" else "Save this theme",
                enabled = kept || saved.size < CustomTheme.SavedMax,
                divider = false,
                onClick = { store(if (kept) saved - custom else saved + custom) },
            )
        }
        SettingsSection("Accent") {
            SwatchRow {
                TintSwatches.forEachIndexed { index, swatch ->
                    Box(Modifier.semantics { contentDescription = "Accent ${index + 1}" }) {
                        val shown = if (index == 0) com.shiny.music.ui.liquid.ShinyRoseDark else swatch
                        TintSwatch(shown, selected = custom.accent == swatch.toArgb()) { use(custom.copy(accent = swatch.toArgb())) }
                    }
                }
            }
            HueBar(
                "Accent colour", hueOf(custom.tint), marked = TintSwatches.none { it.toArgb() == custom.accent }, colorAt = ::accentOfHue,
                onDrag = { onDraft(custom.copy(accent = accentOfHue(it).toArgb())) },
                onDone = { use(custom.copy(accent = accentOfHue(it).toArgb())) },
            )
        }
        SettingsSection("Background") {
            SwatchRow {
                ThemeGround.entries.forEach { ground ->
                    Box(Modifier.border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape).semantics { contentDescription = ground.title }) {
                        TintSwatch(ground.ground, selected = custom.groundColor == 0 && custom.ground == ground) {
                            use(custom.copy(ground = ground, groundColor = 0))
                        }
                    }
                }
            }
            HueBar(
                "Background colour", hueOf(custom.page), marked = custom.groundColor != 0,
                colorAt = { Color.hsv(it.coerceIn(0f, 359.9f), 0.62f, 0.42f) },
                onDrag = { onDraft(custom.copy(groundColor = groundOfHue(it).toArgb())) },
                onDone = { use(custom.copy(groundColor = groundOfHue(it).toArgb())) },
            )
            SettingsSegmentedRow(
                title = "Pattern", options = ThemeBackdrop.entries, selected = custom.backdrop, label = { it.title },
                onSelect = { use(custom.copy(backdrop = it)) }, divider = false,
            )
        }
        SettingsSection("Surfaces") {
            SettingsSegmentedRow(
                title = "Corners", options = ThemeCorners.entries, selected = custom.corners, label = { it.title },
                onSelect = { use(custom.copy(corners = it)) },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsChoiceRow(
                    title = "Material", options = SurfaceMaterial.entries, selected = custom.material,
                    label = { it.name }, onSelect = { use(custom.copy(material = it)) },
                )
            }
            SettingsChoiceRow(
                title = "Player atmosphere", options = Atmosphere.entries, selected = custom.atmosphere,
                label = { it.name }, onSelect = { use(custom.copy(atmosphere = it)) }, divider = false,
            )
        }
    }
}

@Composable
private fun SavedThemeTile(theme: CustomTheme, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Liquid.colors
    val shape = RoundedCornerShape((16f * theme.corners.scale).coerceIn(6f, 24f).dp)
    Box(
        Modifier.size(width = 56.dp, height = 72.dp).clip(shape).background(theme.page)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) colors.label else colors.label.copy(alpha = 0.24f), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.size(22.dp).clip(CircleShape).background(theme.tint)) }
}

@Composable
private fun HueBar(label: String, hue: Float, marked: Boolean, colorAt: (Float) -> Color, onDrag: (Float) -> Unit, onDone: (Float) -> Unit) {
    var held by remember { mutableStateOf<Float?>(null) }
    val haptic = LocalHapticFeedback.current
    val lift by animateFloatAsState(if (held != null) 1f else 0f, tween(160), label = "hueLift")
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    val shown = held ?: hue
    val stops = remember(colorAt) { List(13) { colorAt(it * 30f) } }
    Canvas(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).height(44.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..359f)
                setProgress { done(it.coerceIn(0f, 359f)); true }
            }
            .pointerInput(Unit) {
                fun at(x: Float) = ((x - 14.dp.toPx()) / (size.width - 28.dp.toPx())).coerceIn(0f, 1f) * 359f
                detectTapGestures { done(at(it.x)) }
            }
            .pointerInput(Unit) {
                fun at(x: Float) = ((x - 14.dp.toPx()) / (size.width - 28.dp.toPx())).coerceIn(0f, 1f) * 359f
                detectHorizontalDragGestures(
                    onDragStart = { held = at(it.x) },
                    onDragEnd = { held?.let(done); held = null },
                    onDragCancel = { held?.let(done); held = null },
                ) { change, _ ->
                    change.consume()
                    val before = held
                    val now = at(change.position.x)
                    if (before != null && (before / 30f).toInt() != (now / 30f).toInt()) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    held = now.also(drag)
                }
            },
    ) {
        val inset = 14.dp.toPx()
        val bar = 14.dp.toPx()
        val top = (size.height - bar) / 2f
        drawRoundRect(
            Brush.horizontalGradient(stops, startX = inset, endX = size.width - inset),
            Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2f),
        )
        if (marked || held != null) {
            val center = Offset(inset + (size.width - inset * 2f) * shown / 359f, size.height / 2f)
            drawCircle(Color.Black.copy(alpha = 0.25f), (15f + 4f * lift).dp.toPx(), center)
            drawCircle(Color.White, (14f + 4f * lift).dp.toPx(), center)
            drawCircle(colorAt(shown), (10.5f + 4f * lift).dp.toPx(), center)
        }
    }
}

@Composable
private fun SwatchRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun ThemePreview(look: ThemeLook?, tracks: List<MediaMetadata>) {
    val user = LocalUserColors.current
    val colors = remember(look, user) { look?.colors(user.accent) ?: user }
    val solid = look?.material == SurfaceMaterial.Solid
    val glass = colors.glassTint.copy(alpha = if (solid) 1f else 0.86f)
    CompositionLocalProvider(com.shiny.music.ui.liquid.LocalLiquidColors provides colors) {
        Box(Modifier.fillMaxSize().pageGround(colors.background)) {
            HomeStylePreview(CustomizeLook.homeStyle, tracks, heroFraction = 0.44f)
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(210.dp)
                    .background(Brush.verticalGradient(listOf(colors.background.copy(alpha = 0f), colors.background))),
            )
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth().height(58.dp).clip(Pill).background(glass).border(1.dp, colors.glassRim, Pill).padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreviewArtwork(Modifier.size(40.dp).clip(CircleShape), RoundedCornerShape(0.dp))
                    Text(LocalPreviewTitle.current, style = LiquidTypography.headline, color = colors.label, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp).weight(1f))
                    Icon(Icons.Rounded.PlayArrow, null, tint = colors.label, modifier = Modifier.padding(end = 10.dp).size(28.dp))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.weight(1f).height(62.dp).clip(Pill).background(glass).border(1.dp, colors.glassRim, Pill).padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(Icons.Rounded.Home, Icons.Rounded.GridView, Icons.Rounded.LibraryMusic).forEachIndexed { index, icon ->
                            Box(
                                Modifier.weight(1f).fillMaxSize().clip(Pill)
                                    .background(if (index == 0) colors.label.copy(alpha = 0.12f) else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) { Icon(icon, null, tint = if (index == 0) colors.accent else if (colors.airy) colors.label.copy(alpha = 0.45f) else colors.label, modifier = Modifier.size(27.dp)) }
                        }
                    }
                    Box(
                        Modifier.size(62.dp).clip(CircleShape).background(glass).border(1.dp, colors.glassRim, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Search, null, tint = colors.label, modifier = Modifier.size(27.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CoverRoundingSection(radiusPx: Float, onRadiusChange: (Float) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var lastTick by remember { mutableIntStateOf((radiusPx / 5f).roundToInt()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: radiusPx
    val shape = RoundedCornerShape((shown * 0.48f).dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        PreviewArtwork(Modifier.widthIn(max = 260.dp).fillMaxWidth(0.72f).aspectRatio(1f).clip(shape), RoundedCornerShape(0.dp))
        Text(LocalPreviewTitle.current, style = LiquidTypography.headline, color = Liquid.colors.label,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
        if (LocalPreviewArtist.current.isNotBlank()) {
            Text(LocalPreviewArtist.current, style = LiquidTypography.subheadline, color = Liquid.colors.secondaryLabel,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(28.dp))
        StudioSlider(
            title = "Corner radius", startLabel = "Square", endLabel = "Rounded",
            valueText = "${shown.roundToInt()} px", fraction = shown / CustomizePrefs.CoverRoundingMax,
            onFractionChange = { fraction ->
                val next = fraction * CustomizePrefs.CoverRoundingMax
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
        )
    }
}

@Composable
private fun StudioSlider(
    title: String,
    startLabel: String,
    endLabel: String,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    onFinished: () -> Unit,
    valueText: String,
    enabled: Boolean = true,
) {
    val colors = Liquid.colors
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.5f }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = LiquidTypography.body, color = colors.label, modifier = Modifier.weight(1f))
            Text(valueText, style = LiquidTypography.headline.copy(fontFeatureSettings = "tnum"), color = colors.label)
        }
        BareSlider(title, fraction, onFractionChange, onFinished, enabled)
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(startLabel, style = LiquidTypography.footnote, color = colors.secondaryLabel)
            Text(endLabel, style = LiquidTypography.footnote, color = colors.secondaryLabel)
        }
    }
}

@Composable
private fun BareSlider(title: String, fraction: Float, onFractionChange: (Float) -> Unit, onFinished: () -> Unit, enabled: Boolean) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion() || !CustomizeLook.animations
    var widthPx by remember { mutableFloatStateOf(1f) }
    val shown = fraction.coerceIn(0f, 1f)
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
            .height(48.dp)
            .semantics {
                contentDescription = title
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                if (!enabled) disabled() else setProgress {
                    currentOnChange(it.coerceIn(0f, 1f))
                    currentFinished()
                    true
                }
            }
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
                onDragStarted = { start ->
                    dragging = true
                    dragX = start.x
                    updateFromX(dragX)
                },
                onDragStopped = {
                    dragging = false
                    currentFinished()
                },
            ),
    ) {
        val y = size.height / 2f
        val thumbPx = thumbDiameter.toPx()
        val trackHeight = 5.dp.toPx()
        val usable = (size.width - thumbPx).coerceAtLeast(1f)
        val thumbX = thumbPx / 2f + usable * shown

        drawRoundRect(
            color = colors.fill,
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
    styles: List<T>,
    selected: T,
    nameOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    phone: Boolean = false,
    onPage: ((T) -> Unit)? = null,
    preview: @Composable BoxScope.(T) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = styles.indexOf(selected).coerceAtLeast(0)) { styles.size }
    if (onPage != null) {
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { onPage(styles[it]) }
        }
    }
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = if (phone) minOf(maxWidth * 0.64f, (screenHeight * 0.28f).coerceIn(164.dp, 270.dp))
            else minOf(maxWidth * 0.54f, 206.dp)
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val style = styles[page]
            val active = style == selected
            val colors = Liquid.colors
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier.fillMaxWidth().graphicsLayer {
                    val distance = abs(pagerState.getOffsetDistanceInPages(page)).coerceAtMost(1f)
                    scaleX = if (instant) 1f else 1f - 0.08f * distance
                    scaleY = scaleX
                    alpha = if (instant) 1f else 1f - 0.38f * distance
                }.selectable(active, interactionSource = interaction, indication = rememberRowHighlight(), role = Role.RadioButton) {
                    if (!active) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(style)
                    }
                    if (pagerState.currentPage != page) scope.launch {
                        if (instant) pagerState.scrollToPage(page) else pagerState.animateScrollToPage(page, animationSpec = tween(220))
                    }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val shape = RoundedCornerShape(if (phone) width * 0.105f else 20.dp)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(if (phone) 0.5f else 0.73f).clip(shape)
                        .background(if (phone) colors.background else FrameFill)
                        .then(if (phone) Modifier.border(1.dp, colors.label.copy(alpha = 0.16f), shape) else Modifier)
                        .clearAndSetSemantics { },
                ) {
                    ScaledPlayerViewport(Modifier.fillMaxSize(), virtualWidth = if (phone) 390.dp else 136.dp) {
                        Box(Modifier.fillMaxSize()) { preview(style) }
                    }
                    if (phone) Box(Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    })
                }
                Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(nameOf(style), style = LiquidTypography.headline, color = colors.label, modifier = Modifier.weight(1f, false))
                    if (active) Icon(Icons.Rounded.Check, null, tint = colors.accent, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BlurSection() {
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val (glass, setGlass) = rememberPreference(LiquidGlassGlobalEnabledKey, true)
    val (progressive, setProgressive) = rememberPreference(CustomizePrefs.ProgressiveBlur, true)
    val (quality, setQuality) = rememberEnumPreference(CustomizePrefs.BlurQuality, BlurQuality.High)
    val (strength, setStrength) = rememberPreference(CustomizePrefs.BlurStrength, CustomizePrefs.BlurStrengthDefault)
    val solidTheme = CustomizeLook.themeIsSolid
    val effectiveGlass = supported && glass && !solidTheme
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shownStrength = dragging ?: strength
    var lastTick by remember { mutableIntStateOf((strength / 5f).roundToInt()) }
    val min = CustomizePrefs.BlurStrengthMin
    val max = CustomizePrefs.BlurStrengthMax
    Column(Modifier.fillMaxWidth()) {
        EffectPreview("Background blur", effectiveGlass, setGlass, supported && !solidTheme, virtualWidth = 256.dp,
            blockedNote = if (supported) "Off in the ${CustomizeLook.theme.title} theme" else "Requires Android 12 or newer") {
            com.shiny.music.ui.liquid.customize.BlurPreview(
                on = effectiveGlass,
                progressive = progressive,
                strength = if (quality == BlurQuality.Low) shownStrength * 0.6f else shownStrength,
                title = LocalPreviewTitle.current,
                artist = LocalPreviewArtist.current,
            )
        }
        SettingsToggleRow("Progressive blur", progressive, setProgressive, enabled = effectiveGlass,
            modifier = Modifier.bleedHorizontally(PageMargin), divider = false)
        SettingsChoiceRow(
            title = "Blur quality", options = listOf(BlurQuality.Low, BlurQuality.High),
            selected = quality, label = { it.title }, onSelect = setQuality, enabled = effectiveGlass,
            modifier = Modifier.bleedHorizontally(PageMargin), divider = false,
        )
        Spacer(Modifier.height(18.dp))
        StudioSlider(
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
    EffectPreview("Blur during transitions", effectiveOn, setOn, supported) { ElementBlurPreview(effectiveOn) }
}

@Composable
private fun AnimationSection() {
    val (enabled, setEnabled) = rememberPreference(CustomizePrefs.Animations, true)
    val (speed, setSpeed) = rememberPreference(CustomizePrefs.AnimationSpeed, 1f)
    val haptic = LocalHapticFeedback.current
    val stops = AnimationSpeeds
    val index = stops.indexOfFirst { it >= speed - 0.01f }.takeIf { it >= 0 } ?: stops.lastIndex
    Column(Modifier.fillMaxWidth()) {
        EffectPreview("Animate controls", enabled, setEnabled) { AnimationPreview(enabled, speed) }
        Spacer(Modifier.height(18.dp))
        StudioSlider(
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
private fun EffectPreview(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supported: Boolean = true,
    virtualWidth: Dp = 130.dp,
    blockedNote: String = "Requires Android 12 or newer",
    preview: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScaledPlayerViewport(
            Modifier.widthIn(max = 208.dp).fillMaxWidth().aspectRatio(0.80f)
                .clip(RoundedCornerShape(24.dp)).background(FrameFill).clearAndSetSemantics { },
            virtualWidth = virtualWidth,
        ) { preview() }
        Spacer(Modifier.height(20.dp))
        SettingsToggleRow(
            title = label, checked = checked, onCheckedChange = onCheckedChange, enabled = supported,
            subtitle = if (supported) null else blockedNote,
            divider = false, modifier = Modifier.bleedHorizontally(PageMargin),
        )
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
        if (part.isPinnedTop(style)) return
        draggingPart = part
        dragOffsetY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun stepDrag(part: HomePart, dy: Float) {
        if (draggingPart != part || part.isPinnedTop(style)) return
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
            if (prev.isPinnedTop(style)) {
                dragOffsetY = 0f
                break
            }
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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
            Text(text = "Home screen", style = LiquidTypography.title3, color = Liquid.colors.label, modifier = Modifier.weight(1f))
            AnimatedVisibility(visible = hasEdits, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = "Reset",
                    style = LiquidTypography.subheadline,
                    color = Liquid.colors.accent,
                    modifier = Modifier
                        .clip(Pill)
                        .clickable(role = Role.Button) {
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
                        .padding(horizontal = 12.dp, vertical = 13.dp),
                )
            }
        }
        AnimatedContent(
            targetState = style to inUse,
            transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
            label = "homeScreenStyle",
        ) { (shownStyle, used) ->
            Text(
                text = if (used) "Drag to reorder" else "Editing ${shownStyle.title} · Drag to reorder",
                style = LiquidTypography.footnote,
                color = Liquid.colors.secondaryLabel,
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
            )
        }
        Column(Modifier.fillMaxWidth()) {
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
                                        .background(Liquid.colors.fill)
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
                            reorderable = !topPart.isPinnedTop(style),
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
    reorderable: Boolean = true,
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
                        .background(Liquid.colors.fill)
                } else {
                    Modifier
                }
            )
            .then(
                if (reorderable) {
                    Modifier.pointerInput(part) {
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
                } else {
                    Modifier
                }
            )
            .clickable(interaction, indication = null, enabled = enabled) { onShownChange(!shown) }
            .padding(start = if (indented) 16.dp else 0.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = 28.dp, height = 32.dp)
                .then(
                    if (reorderable) {
                        Modifier.pointerInput(part) {
                            detectVerticalDragGestures(
                                onDragStart = { latestStart() },
                                onDragEnd = { latestEnd() },
                                onDragCancel = { latestEnd() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    latestDelta(dragAmount)
                                },
                            )
                        }
                    } else {
                        Modifier
                    }
                ),
        ) {
            if (reorderable) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder $title",
                    tint = Liquid.colors.label.copy(alpha = if (dragging) 0.92f else 0.55f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = title,
            style = SwipeSubtitleStyle.copy(
                fontSize = if (indented) 15.sp else 16.sp,
                fontWeight = if (indented) FontWeight.Medium else FontWeight.SemiBold,
            ),
            color = Liquid.colors.label,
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
    val (anywhere, setAnywhere) = rememberPreference(CustomizePrefs.SwipeDownAnywhere, true)
    var toRight by rememberSaveable { mutableStateOf(true) }
    val colors = Liquid.colors
    val haptic = LocalHapticFeedback.current
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    Column(Modifier.fillMaxWidth()) {
        SettingsToggleRow("Swipe down to close player", anywhere, setAnywhere, divider = false,
            modifier = Modifier.bleedHorizontally(PageMargin))
        SettingsToggleRow("Swipe songs in lists", swipeOn, setSwipeOn, divider = false,
            modifier = Modifier.bleedHorizontally(PageMargin))
        AnimatedVisibility(
            visible = swipeOn,
            enter = fadeIn(tween(if (instant) 0 else 180)),
            exit = fadeOut(tween(if (instant) 0 else 110)),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                com.shiny.music.ui.liquid.LiquidSegmentedControl(
                    items = listOf("Swipe left", "Swipe right"),
                    selectedIndex = if (toRight) 1 else 0,
                    onSelect = { toRight = it == 1 },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                )
                Box(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.quaternaryFill)
                    .padding(vertical = 12.dp)) {
                    com.shiny.music.ui.liquid.customize.SongSwipePreview(toRight, { toRight = it }) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            PreviewArtwork(Modifier.size(46.dp), RoundedCornerShape(10.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(LocalPreviewTitle.current, style = LiquidTypography.headline, color = colors.label,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(LocalPreviewArtist.current.ifBlank { "Now Playing" }, style = LiquidTypography.footnote,
                                    color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Text("Try swiping the song above", style = LiquidTypography.footnote, color = colors.secondaryLabel,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 16.dp))
                val selected = if (toRight) right else left
                SongSwipeAction.entries.forEach { action ->
                    val checked = action == selected
                    val tint by animateColorAsState(if (checked) colors.accent else colors.secondaryLabel,
                        tween(if (instant) 0 else 150), label = "swipeTint")
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp))
                            .selectable(checked, interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRowHighlight(), role = Role.RadioButton) {
                                if (!checked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    if (toRight) setRight(action) else setLeft(action)
                                }
                            }.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(action.icon), null, tint = tint, modifier = Modifier.size(22.dp))
                        Text(action.title, style = LiquidTypography.body, color = colors.label,
                            modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                        AnimatedVisibility(checked, enter = fadeIn(tween(if (instant) 0 else 160)), exit = fadeOut(tween(if (instant) 0 else 90))) {
                            Icon(Icons.Rounded.Check, null, tint = colors.accent, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTrackText(track: MediaMetadata? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(track?.title ?: LocalPreviewTitle.current, color = Color.White, fontWeight = FontWeight.SemiBold,
            fontSize = 7.sp, lineHeight = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track?.artists?.joinToString { it.name }.orEmpty().ifBlank { LocalPreviewArtist.current.ifBlank { "Now Playing" } },
            color = Color.White.copy(alpha = 0.72f), fontSize = 6.sp, lineHeight = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SongListStylePreview(style: SongListStyle) {
    val connection = LocalPlayerConnection.current
    val windows = connection?.queueWindows?.collectAsState()?.value.orEmpty()
    val index = connection?.currentWindowIndex?.collectAsState()?.value ?: 0
    val tracks = remember(windows, index) {
        val start = index.coerceIn(0, (windows.size - 8).coerceAtLeast(0))
        windows.subList(start, minOf(start + 8, windows.size)).mapNotNull { it.mediaItem.metadata }
    }
    val radius = RoundedCornerShape(5.dp)
    when (style) {
        SongListStyle.List -> Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp, top = 16.dp)) {
            Text("Songs", color = Ink, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 13.sp)
            Spacer(Modifier.height(10.dp))
            repeat(5) { i ->
                val track = tracks.getOrNull(i)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalPreviewArtwork provides (track?.thumbnailUrl ?: LocalPreviewArtwork.current)) {
                        PreviewArtwork(Modifier.size(20.dp), radius)
                    }
                    Spacer(Modifier.width(6.dp))
                    PreviewTrackText(track)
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
            cards.forEachIndexed { i, (fill, scale, top) ->
                StackPreviewCard(fill, scale, top, 40.dp, tracks.getOrNull(i))
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 132.dp)) {
                StackPreviewCard(Color(0xFF6E2F2C), 0.94f, 0.dp, 36.dp, tracks.getOrNull(4))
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
                        .background(androidx.compose.ui.graphics.lerp(pill.fill, Color.Black, 0.38f))
                        .padding(horizontal = 3.dp),
                ) {
                    val track = tracks.getOrNull(idx)
                    CompositionLocalProvider(LocalPreviewArtwork provides (track?.thumbnailUrl ?: LocalPreviewArtwork.current)) {
                        PreviewArtwork(Modifier.size(13.dp), RoundedCornerShape(3.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    PreviewTrackText(track)
                }
            }
        }
    }
}

@Composable
private fun StackPreviewCard(fill: Color, scale: Float, top: Dp, height: Dp, track: MediaMetadata? = null, focused: Boolean = false) {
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
        PreviewTrackText(track, Modifier.padding(start = 8.dp, top = 6.dp, end = 56.dp))
        CompositionLocalProvider(LocalPreviewArtwork provides (track?.thumbnailUrl ?: LocalPreviewArtwork.current)) {
            PreviewArtwork(
                modifier = Modifier.align(Alignment.TopEnd)
                    .padding(top = if (focused) 12.dp else 6.dp, end = 7.dp)
                    .size(if (focused) 46.dp else 34.dp),
                shape = RoundedCornerShape(6.dp),
            )
        }
    }
}

@Composable
private fun ElementBlurPreview(on: Boolean) {
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val focus = remember { Animatable(1f) }
    LaunchedEffect(on, instant) {
        if (!instant) {
            focus.snapTo(0f)
            focus.animateTo(1f, tween(620))
        } else focus.snapTo(1f)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PreviewArtwork(Modifier.size(94.dp).graphicsLayer {
            scaleX = 0.7f + focus.value * 0.3f
            scaleY = scaleX
            val radius = (1f - focus.value) * 12.dp.toPx()
            renderEffect = if (on && radius > 0.5f) BlurEffectCache.get(radius) else null
        })
    }
}

@Composable
private fun AnimationPreview(enabled: Boolean, speed: Float) {
    val travel = remember { Animatable(1f) }
    val instant = rememberReducedMotion() || !enabled
    LaunchedEffect(instant, speed) {
        if (instant) travel.snapTo(1f) else {
            travel.snapTo(0f)
            travel.animateTo(1f, tween(650))
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PreviewArtwork(Modifier.size(92.dp).graphicsLayer {
            val t = travel.value
            translationY = (1f - t) * 38.dp.toPx()
            scaleX = 0.58f + 0.42f * t
            scaleY = scaleX
        })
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
    Triple(0f, 1.6f, "Stay for the sunrise"),
    Triple(1.7f, 3.7f, "The streets are quiet"),
    Triple(3.9f, 6.4f, "And the city is ours"),
)

@Composable
private fun LyricsTextOptions() {
    val (size, setSize) = rememberEnumPreference(LiquidPrefs.LyricsTextSize, LyricsTextSize.Medium)
    val (font, setFont) = rememberEnumPreference(LiquidPrefs.LyricsTextFont, LyricsTextFont.Default)
    val (ink, setInk) = rememberEnumPreference(LiquidPrefs.LyricsTextInk, LyricsTextInk.White)
    Spacer(Modifier.height(14.dp))
    AudioGlassChipRow(
        chips = LyricsTextSize.entries.map { GlassChipItem(it.name, it.title) },
        selectedKey = size.name,
        onSelect = { setSize(LyricsTextSize.valueOf(it)) },
    )
    Spacer(Modifier.height(8.dp))
    AudioGlassChipRow(
        chips = LyricsTextFont.entries.map { GlassChipItem(it.name, it.title) },
        selectedKey = font.name,
        onSelect = { setFont(LyricsTextFont.valueOf(it)) },
    )
    Spacer(Modifier.height(8.dp))
    AudioGlassChipRow(
        chips = LyricsTextInk.entries.map { GlassChipItem(it.name, it.title, dot = it.color.takeIf { c -> c != Color.Unspecified }) },
        selectedKey = ink.name,
        onSelect = { setInk(LyricsTextInk.valueOf(it)) },
    )
}

@Composable
private fun LyricsEffectOptions() {
    val context = LocalContext.current
    val bleed = Modifier.bleedHorizontally(PageMargin)
    val (layout, setLayout) = rememberEnumPreference(LyricsFxPrefs.Layout, LyricsLayout.Page)
    val (_, setLockScreen) = rememberPreference(LyricsFxPrefs.LockScreen, false)
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        setLockScreen(granted)
        if (!granted) Toast.makeText(context, "Allow notifications to show lyrics on the lock screen", Toast.LENGTH_LONG).show()
    }
    val motionOn = CustomizeLook.animations && !rememberReducedMotion()
    val (background, setBackground) = rememberEnumPreference(LyricsFxPrefs.Background, LyricsBackground.Player)
    val wordSetting by rememberPreference(LiquidPrefs.WordByWord, true)
    val words = wordSetting && CustomizeLook.lyricsStyle.words
    Column(bleed) {
        SettingsSection("Layout") {
            SettingsSegmentedRow(
                title = "Lines", options = LyricsLayout.entries, selected = layout, label = { it.title }, onSelect = setLayout,
            )
            SettingsSegmentedRow(
                title = "Background", options = LyricsBackground.entries, selected = background, label = { it.title },
                onSelect = setBackground, divider = false,
            )
        }
        SettingsSection("Words", footer = if (words) null else "Greyed out options need words to light one by one.") {
            LyricsEffectToggle("Spring", LyricsFxPrefs.Spring, enabled = words && motionOn)
            LyricsEffectToggle("Syllable by syllable", LyricsFxPrefs.Syllables, enabled = words)
            LyricsEffectToggle("Colour follows the voice", LyricsFxPrefs.Voice, enabled = words)
            LyricsEffectToggle("Duet colours", LyricsFxPrefs.Duet)
            LyricsEffectToggle("Breathing line", LyricsFxPrefs.Breathe, enabled = motionOn, divider = false)
        }
        SettingsSection("Controls") {
            LyricsEffectToggle("Tap a word to jump", LyricsFxPrefs.TapWord)
            LyricsEffectToggle("Lyric-shaped seek bar", LyricsFxPrefs.ShapedBar)
            LyricsEffectToggle("Lock screen lyrics", LyricsFxPrefs.LockScreen, divider = false) { on ->
                val needsPermission = on && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else setLockScreen(on)
            }
        }
    }
}

@Composable
private fun LyricsEffectToggle(
    title: String,
    key: Preferences.Key<Boolean>,
    enabled: Boolean = true,
    divider: Boolean = true,
    onChange: ((Boolean) -> Unit)? = null,
) {
    val (on, setOn) = rememberPreference(key, false)
    SettingsToggleRow(title, on && enabled, onChange ?: setOn, enabled = enabled, divider = divider)
}

@Composable
private fun LyricsLivePreview(style: LyricsStyle) {
    val artwork = com.shiny.music.ui.liquid.customize.LocalPreviewArtwork.current
    val look = rememberLyricsLook(artwork)
    val ink = look.inkColor()
    val tones = com.shiny.music.ui.liquid.rememberArtworkTones(artwork, com.shiny.music.ui.liquid.NeutralTones)
    val sky = remember(tones) {
        val (_, middle, zenith) = com.shiny.music.ui.liquid.player.LyricsSky.of(tones)
        Brush.verticalGradient(listOf(zenith, middle))
    }
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val clock = remember { Animatable(2.8f) }
    LaunchedEffect(style, instant) {
        if (instant) clock.snapTo(2.8f) else {
            clock.snapTo(0f)
            clock.animateTo(6.2f, tween(6200, easing = LinearEasing))
        }
    }
    val time = remember(clock) { { clock.value } }
    Column(
        Modifier.fillMaxSize()
            .background(sky)
            .padding(horizontal = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
    ) {
        PreviewLines.forEachIndexed { index, (start, end, text) ->
            LyricPreviewLine(style, index, start, end, text, time, alignEnd = index == 2, ink = ink, look = look)
        }
    }
}

@Composable
private fun LyricPreviewLine(style: LyricsStyle, index: Int, start: Float, end: Float, text: String, time: () -> Float, alignEnd: Boolean, ink: Color, look: com.shiny.music.ui.liquid.player.LyricsLook) {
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
    val lift by animateFloatAsState(if (phase.active) 1f else 0f, if (rememberReducedMotion()) snap() else tween(220), label = "lyricLift")
    val delayPx = if (style.cascade) index * 2f else 0f
    val annotated = remember(words, phase, style.glow, style.rise) {
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                val on = phase.active && i < phase.lit
                withStyle(
                    SpanStyle(
                        color = when {
                            on -> ink
                            phase.past -> ink.copy(alpha = 0.3f)
                            else -> ink.copy(alpha = 0.32f)
                        },
                        shadow = if (on && style.glow) Shadow(ink.copy(alpha = 0.8f), blurRadius = 10f) else null,
                        baselineShift = if (on && style.rise) androidx.compose.ui.text.style.BaselineShift(0.08f) else null,
                    ),
                ) { append(word) }
                if (i < words.lastIndex) append(' ')
            }
        }
    }
    Text(
        text = annotated,
        fontFamily = look.font.family ?: InterDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp * look.size.scale * look.font.scale,
        lineHeight = 15.sp * look.size.scale * look.font.scale,
        letterSpacing = if (look.font.family == null) (-0.03).em else 0.em,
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
    val reduceMotion = rememberReducedMotion() || !CustomizeLook.animations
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
            Text("9:41", color = Ink, fontSize = 7.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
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
        PreviewTrackText(modifier = Modifier.padding(horizontal = 10.dp))
    }
}

@Composable
private fun NavBarPreview(shown: Boolean) {
    val reduceMotion = rememberReducedMotion() || !CustomizeLook.animations
    val visible by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "navBarPreview",
    )
    Column(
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
    ) {
        PreviewArtwork(Modifier.padding(start = 10.dp, top = 12.dp, end = 10.dp).fillMaxWidth().height(88.dp))
        PreviewTrackText(modifier = Modifier.padding(start = 10.dp, top = 8.dp, end = 10.dp))
    }
}
