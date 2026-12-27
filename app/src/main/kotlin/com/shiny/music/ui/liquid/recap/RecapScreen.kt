package com.shiny.music.ui.liquid.recap

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.shiny.music.LocalDatabase
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.db.entities.Song
import com.shiny.music.stats.ImportedListening
import com.shiny.music.stats.LiveListens
import com.shiny.music.stats.PlayHistory
import com.shiny.music.stats.Recap
import com.shiny.music.stats.RecapChapter
import com.shiny.music.stats.RecapPeriod
import com.shiny.music.stats.RecapReport
import com.shiny.music.stats.RecapSpan
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalLiquidColors
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.liquidDarkColors
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.stats.StatsEase
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ChapterMs = 7_500f
private const val FlightMs = 900
private const val HoldMs = 220L
private val CoverShape = RoundedCornerShape(10)
private val Ink = Color.White

internal fun recapRoute(period: RecapPeriod) = "recap/${period.key}"

@Composable
fun RecapScreen(navController: NavController, key: String?) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val actions = rememberLiquidActions(navController)
    val today = remember { LocalDate.now() }
    val firstDay = remember { WeekFields.of(context.resources.configuration.locales[0]).firstDayOfWeek }
    val voice = remember(context) { RecapVoice(context) }
    var missing by remember { mutableStateOf(false) }
    val report by produceState<RecapReport?>(null, key) {
        val period = RecapPeriod.parse(key)
        value = period?.let {
            withContext(Dispatchers.Default) { Recap.report(PlayHistory.events(database).first(), it, today, LiveListens.heard(), ImportedListening.flow(database).first()) }
        }
        missing = value == null
    }
    LaunchedEffect(missing) { if (missing) navController.navigateUp() }

    val activity = LocalActivity.current
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val wasLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            if (wasLight != null) controller.isAppearanceLightStatusBars = wasLight
        }
    }

    CompositionLocalProvider(LocalLiquidColors provides liquidDarkColors()) {
        val shown = report
        if (shown == null) {
            Box(Modifier.fillMaxSize().drawBehind { drawRect(NeutralTones.deep) })
        } else {
            Story(
                report = shown,
                voice = voice,
                today = today,
                firstDay = firstDay,
                onPlay = { songs, title -> actions?.playSongs(title, songs) },
                onClose = { navController.navigateUp() },
            )
        }
    }
}

@Composable
private fun Story(
    report: RecapReport,
    voice: RecapVoice,
    today: LocalDate,
    firstDay: DayOfWeek,
    onPlay: (List<Song>, String) -> Unit,
    onClose: () -> Unit,
) {
    val chapters = report.chapters
    var index by rememberSaveable { mutableIntStateOf(0) }
    val chapter = chapters[index.coerceIn(chapters.indices)]
    var look by remember { mutableStateOf<Int?>(null) }
    val face by produceState(report.topArtists.firstOrNull()?.photo, report) {
        val id = report.topArtists.firstOrNull()?.id
        if (value == null && id != null) {
            value = withContext(Dispatchers.IO) { withTimeoutOrNull(8_000) { YouTube.artist(id).getOrNull() } }?.artist?.thumbnail
        }
    }
    var answer by rememberSaveable { mutableStateOf<Int?>(null) }
    var holding by remember { mutableStateOf(false) }
    val reduced = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val talking = remember(context) {
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)

    fun next() { if (index < chapters.lastIndex) index++ }
    fun previous() { if (index > 0) index-- }

    val song = when {
        chapter == RecapChapter.Guess && answer != null -> report.topSongs.first().song
        look != null && chapter == RecapChapter.Days -> report.cells[look!!.coerceAtMost(report.cells.lastIndex)].standout
        look != null && chapter == RecapChapter.Clock -> report.hours[look!!.coerceAtMost(23)].standout
        else -> report.songFor(chapter)
    }
    val coming = chapters.getOrNull(index + 1)?.let(report::songFor)
    val sound = rememberStorySound(song, coming, still = !resumed || (holding && look == null))

    val elapsed = remember(index) { mutableFloatStateOf(0f) }
    val waiting = holding || !resumed || talking || chapter == RecapChapter.Card || (chapter == RecapChapter.Guess && answer == null)
    LaunchedEffect(index, waiting) {
        if (waiting) return@LaunchedEffect
        var last = withFrameNanos { it }
        val length = if (chapter == RecapChapter.Guess) 2_400f else ChapterMs
        while (elapsed.floatValue < 1f) {
            val now = withFrameNanos { it }
            elapsed.floatValue += (now - last) / 1_000_000f / length
            last = now
        }
        next()
    }

    val ground = rememberArtworkTones((song ?: report.topSongs.first().song).thumbnailUrl, NeutralTones)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing

    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            val base = recapGround(ground)
            drawRect(Brush.verticalGradient(listOf(base, lerp(base, Color.Black, 0.45f))))
        },
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val left = insets.getLeft(density, LayoutDirection.Ltr).toFloat()
        val right = insets.getRight(density, LayoutDirection.Ltr).toFloat()
        val top = insets.getTop(density).toFloat()
        val bottom = insets.getBottom(density).toFloat()
        val wide = width > height
        val edge = with(density) { 24.dp.toPx() }
        val bar = with(density) { 78.dp.toPx() }
        val frame = remember(width, height, left, right, top, bottom) {
            if (wide) {
                Frame(left + edge, top + bar, (width - left - right) / 2f - edge * 1.5f, height - top - bottom - bar - edge)
            } else {
                Frame(left + edge, top + bar, width - left - right - edge * 2f, (height - top - bottom - bar) * 0.6f)
            }
        }
        val scenes = remember(report, frame, firstDay, rtl, face != null) {
            RecapStage.scenes(report, frame, firstDay, face != null).mapValues { (name, scene) ->
                if (rtl && (name == RecapChapter.Days || name == RecapChapter.Guess)) scene.mirrored(frame) else scene
            }
        }
        val scene = scenes.getValue(chapter)
        val spots by rememberUpdatedState(scene.spots)
        val now by rememberUpdatedState(chapter)
        val advance by rememberUpdatedState(::next)
        val back by rememberUpdatedState(::previous)
        val leave by rememberUpdatedState(onClose)

        fun pick(tag: Int) {
            if (answer != null) return
            answer = tag
            val right = report.guess[tag].id == report.topSongs.first().song.id
            haptic.performHapticFeedback(if (right) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        }

        fun nearest(at: Offset): Int? = spots.minByOrNull { (it.x - at.x) * (it.x - at.x) + (it.y - at.y) * (it.y - at.y) }?.tag

        val nextLabel = stringResource(R.string.recap_next)
        val previousLabel = stringResource(R.string.recap_previous)
        val choices = if (chapter == RecapChapter.Guess && answer == null) report.guess.map { stringResource(R.string.recap_choose, it.title) } else emptyList()

        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    customActions = buildList {
                        if (index < chapters.lastIndex) add(CustomAccessibilityAction(nextLabel) { next(); true })
                        if (index > 0) add(CustomAccessibilityAction(previousLabel) { previous(); true })
                        choices.forEachIndexed { i, label -> add(CustomAccessibilityAction(label) { pick(i); true }) }
                    }
                }
                .pointerInput(rtl, width) {
                    val slop = viewConfiguration.touchSlop
                    val far = 56.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (now == RecapChapter.Card) return@awaitEachGesture
                        var last = down.position
                        val quick = withTimeoutOrNull(HoldMs) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                                last = change.position
                                if (!change.pressed) return@withTimeoutOrNull true
                                if ((last - down.position).getDistance() > slop) return@withTimeoutOrNull false
                            }
                            @Suppress("UNREACHABLE_CODE") false
                        }
                        when (quick) {
                            true -> {
                                val hit = if (now == RecapChapter.Guess && answer == null) {
                                    spots.firstOrNull { abs(it.x - last.x) < it.size / 2f && abs(it.y - last.y) < it.size / 2f }
                                } else null
                                val backwards = if (rtl) last.x > width * 0.7f else last.x < width * 0.3f
                                when {
                                    hit != null -> pick(hit.tag)
                                    backwards -> back()
                                    else -> advance()
                                }
                            }
                            false -> {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    last = change.position
                                    if (!change.pressed) break
                                }
                                val moved = last - down.position
                                when {
                                    abs(moved.x) > abs(moved.y) && abs(moved.x) > far -> if ((moved.x > 0) == rtl) advance() else back()
                                    moved.y > far * 1.6f && moved.y > abs(moved.x) -> leave()
                                }
                            }
                            null -> try {
                                holding = true
                                val closer = now == RecapChapter.Days || now == RecapChapter.Clock
                                fun inspect(at: Offset) {
                                    val tag = nearest(at)
                                    if (tag != look) {
                                        look = tag
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    }
                                }
                                if (closer) inspect(last)
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                    if (closer) inspect(change.position)
                                }
                            } finally {
                                holding = false
                                look = null
                            }
                        }
                    }
                },
        ) {
            scenes.forEach { (name, set) ->
                if (name == RecapChapter.Days || name == RecapChapter.Clock) StageBack(name, name == chapter, report, set.spots, frame, voice)
            }
            StageFront(chapter, report, frame, look, reduced, face)
            Covers(report, chapter, scenes, reduced, look, answer)

            if (chapter == RecapChapter.Card) {
                RecapEnding(
                    report = report,
                    voice = voice,
                    firstDay = firstDay,
                    onPlay = { onPlay(report.topSongs.map { it.song }, voice.recapName(report.period)) },
                    onAgain = { answer = null; index = 0 },
                    modifier = Modifier.fillMaxSize().padding(with(density) {
                        androidx.compose.foundation.layout.PaddingValues.Absolute(left.toDp(), (top + bar).toDp(), right.toDp(), bottom.toDp())
                    }),
                )
            } else {
                val words = when {
                    look != null && chapter == RecapChapter.Days -> voice.cell(report, look!!.coerceAtMost(report.cells.lastIndex))
                    look != null && chapter == RecapChapter.Clock -> voice.hourCell(report, look!!.coerceAtMost(23))
                    else -> voice.chapter(chapter, report, today, answer)
                }
                val gap = with(density) { 20.dp.toPx() }
                val area = if (wide) {
                    Frame(frame.left + frame.width + edge, frame.top, width - right - edge - (frame.left + frame.width + edge), frame.height)
                } else {
                    Frame(frame.left, frame.top + frame.height + gap, frame.width, height - bottom - frame.top - frame.height - gap * 1.4f)
                }
                WordsPane(
                    chapter = chapter,
                    words = words,
                    minutes = report.minutes.takeIf { chapter == RecapChapter.Open },
                    voice = voice,
                    reduced = reduced,
                    steady = look != null,
                    centered = wide,
                    modifier = with(density) {
                        Modifier.align(AbsoluteAlignment.TopLeft)
                            .absoluteOffset(area.left.toDp(), area.top.toDp())
                            .size(area.width.toDp(), area.height.toDp())
                    },
                )
            }

            TopBar(
                title = voice.recapName(report.period),
                count = chapters.size,
                index = index,
                elapsed = elapsed,
                soundOn = sound,
                onClose = onClose,
                modifier = with(density) {
                    Modifier.padding(androidx.compose.foundation.layout.PaddingValues.Absolute(left.toDp(), top.toDp(), right.toDp(), 0.dp))
                },
            )
        }
    }
}

private fun Scene.mirrored(frame: Frame): Scene {
    fun flip(x: Float) = frame.cx * 2f - x
    return Scene(slots.map { it.copy(place = it.place.copy(x = flip(it.place.x))) }, spots.map { it.copy(x = flip(it.x)) })
}

@Composable
private fun rememberStorySound(song: Song?, coming: Song?, still: Boolean): Boolean? {
    val connection = LocalPlayerConnection.current ?: return null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val own = remember(connection) { connection.gate?.inSession != true }
    if (!own) return null
    val on by rememberPreference(LiquidPrefs.RecapSound, true)
    val mainPlaying by connection.isPlaying.collectAsState()
    val activity = LocalActivity.current
    val resume = rememberSaveable { connection.isPlaying.value }
    val player = remember(connection) {
        if (connection.isPlaying.value) connection.pause()
        RecapSound(context.applicationContext, connection.service, scope)
    }
    DisposableEffect(player) {
        onDispose {
            player.release()
            if (resume && activity?.isChangingConfigurations != true && !connection.player.playWhenReady) connection.play()
        }
    }
    LaunchedEffect(on) { player.muted = !on }
    LaunchedEffect(still, mainPlaying) { player.hold(still || mainPlaying) }
    LaunchedEffect(song?.id, coming?.id) {
        delay(260)
        player.play(song, coming)
    }
    return on
}

@Composable
private fun TopBar(title: String, count: Int, index: Int, elapsed: State<Float>, soundOn: Boolean?, onClose: () -> Unit, modifier: Modifier) {
    var sound by rememberPreference(LiquidPrefs.RecapSound, true)
    Column(modifier.fillMaxWidth().padding(top = 10.dp)) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(3.dp).graphicsLayer()) {
            val gap = 4.dp.toPx()
            val each = (size.width - gap * (count - 1)) / count
            val round = CornerRadius(size.height / 2f)
            repeat(count) { i ->
                val x = if (rtl) size.width - each - i * (each + gap) else i * (each + gap)
                drawRoundRect(Ink.copy(alpha = 0.26f), Offset(x, 0f), Size(each, size.height), round)
                val filled = when {
                    i < index || (i == index && i == count - 1) -> 1f
                    i == index -> elapsed.value.coerceIn(0f, 1f)
                    else -> 0f
                }
                if (filled > 0f) {
                    val w = each * filled
                    drawRoundRect(Ink, Offset(if (rtl) x + each - w else x, 0f), Size(w, size.height), round)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = Ink, style = LiquidTypography.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (soundOn != null) {
                GlassIconButton(
                    icon = if (soundOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    onClick = { sound = !sound },
                    kind = GlassKind.Clear,
                    backdrop = null,
                    tint = Ink,
                    contentDescription = stringResource(if (soundOn) R.string.recap_sound_off else R.string.recap_sound_on),
                )
                Spacer(Modifier.width(8.dp))
            }
            GlassIconButton(
                icon = Icons.Rounded.Close,
                onClick = onClose,
                kind = GlassKind.Clear,
                backdrop = null,
                tint = Ink,
                contentDescription = stringResource(R.string.recap_close),
            )
        }
    }
}

@Composable
private fun BoxScope.Covers(
    report: RecapReport,
    chapter: RecapChapter,
    scenes: Map<RecapChapter, Scene>,
    reduced: Boolean,
    look: Int?,
    answer: Int?,
) {
    val largest = remember(scenes) {
        HashMap<String, Float>().apply {
            scenes.values.forEach { scene -> scene.slots.forEach { merge(it.url, it.place.size, ::maxOf) } }
        }
    }
    var active by remember { mutableStateOf<List<Flight>>(emptyList()) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(chapter, scenes) {
        val count = active.size
        val from = active.associate {
            it.id to (it.url to mix(it.from, it.to, StatsEase.transform(staggered(progress.value, it.order, count))))
        }.filterValues { it.second.alpha > 0.02f }
        val scene = scenes.getValue(chapter)
        progress.snapTo(0f)
        active = flights(if (reduced) emptyMap() else from, scene).let { all ->
            if (reduced) all.map { Flight(it.id, it.url, it.to.copy(alpha = 0f), it.to, it.tag, 0) } else all
        }
        progress.animateTo(1f, tween(if (reduced) 200 else FlightMs, easing = LinearEasing))
        active = active.filter { it.to.alpha > 0f }
    }
    val right = if (chapter == RecapChapter.Guess && answer != null) report.guess.indexOfFirst { it.id == report.topSongs.first().song.id } else null
    val count = active.size
    active.forEach { flight ->
        key(flight.id) {
            Cover(
                flight = flight,
                base = largest[flight.url] ?: flight.to.size,
                progress = { StatsEase.transform(staggered(progress.value, flight.order, count)) },
                raised = flight.tag >= 0 && (flight.tag == look || flight.tag == right),
                faded = right != null && flight.tag >= 0 && flight.tag != right,
                reduced = reduced,
            )
        }
    }
}

@Composable
private fun BoxScope.Cover(flight: Flight, base: Float, progress: () -> Float, raised: Boolean, faded: Boolean, reduced: Boolean) {
    val lift by animateFloatAsState(if (raised) 1f else 0f, if (reduced) snap() else spring(0.8f, 620f), label = "lift")
    val dim by animateFloatAsState(if (faded) 0.24f else 1f, tween(260), label = "dim")
    val side = with(LocalDensity.current) { base.toDp() }
    val url = remember(flight.url, base) { flight.url.resize(base.roundToInt(), base.roundToInt()) }
    val movement by rememberUpdatedState(flight)
    Artwork(
        model = url,
        fallbackModel = flight.url,
        shape = CoverShape,
        scaleCorners = false,
        modifier = Modifier
            .align(AbsoluteAlignment.TopLeft)
            .zIndex(if (raised) 1f else 0f)
            .requiredSize(side)
            .graphicsLayer {
                val at = mix(movement.from, movement.to, progress())
                translationX = at.x - base / 2f
                translationY = at.y - base / 2f
                val scale = at.size / base * (1f + 0.2f * lift * (180f / at.size.coerceAtLeast(60f)).coerceIn(0.3f, 1f))
                scaleX = scale
                scaleY = scale
                rotationZ = at.turn
                alpha = at.alpha * dim
            },
    )
}

@Composable
private fun BoxScope.StageBack(kind: RecapChapter, shown: Boolean, report: RecapReport, spots: List<Spot>, frame: Frame, voice: RecapVoice) {
    val measurer = rememberTextMeasurer()
    val style = LiquidTypography.footnote.copy(color = Ink.copy(alpha = 0.6f), fontWeight = FontWeight.SemiBold)
    AnimatedVisibility(shown, Modifier.matchParentSize(), enter = fadeIn(tween(420, 180)), exit = fadeOut(tween(160))) {
        Canvas(Modifier.fillMaxSize()) {
            if (kind == RecapChapter.Days) {
                spots.forEach { spot ->
                    val cell = report.cells[spot.tag]
                    if (cell.standout == null || cell.standout.thumbnailUrl.isNullOrBlank()) {
                        drawRoundRect(
                            Ink.copy(alpha = if (cell.ahead) 0.035f else 0.08f),
                            Offset(spot.x - spot.size / 2f, spot.y - spot.size / 2f),
                            Size(spot.size, spot.size),
                            CornerRadius(spot.size * 0.1f),
                        )
                    }
                }
                if (report.period.span == RecapSpan.Month && spots.size >= 14) {
                    val first = spots.minOf { it.y }
                    val room = first - spots[0].size / 2f - frame.top
                    if (room > 22.dp.toPx()) {
                        spots.drop(7).take(7).forEach { spot ->
                            val name = report.cells[spot.tag].date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW_STANDALONE, java.util.Locale.getDefault())
                            val text = measurer.measure(name, style)
                            drawText(text, topLeft = Offset(spot.x - text.size.width / 2f, first - spot.size / 2f - text.size.height - 4.dp.toPx()))
                        }
                    }
                }
            } else {
                spots.filter { report.hours[it.tag].ms <= 0 }.forEach { drawCircle(Ink.copy(alpha = 0.16f), 2.5.dp.toPx(), Offset(it.x, it.y)) }
                listOf(0, 6, 12, 18).forEach { hour ->
                    val text = measurer.measure(voice.hour(hour), style)
                    val spot = spots[hour]
                    val pull = 0.64f
                    val x = frame.cx + (spot.x - frame.cx) * pull
                    val y = frame.cy + (spot.y - frame.cy) * pull
                    drawText(text, topLeft = Offset(x - text.size.width / 2f, y - text.size.height / 2f))
                }
            }
        }
    }
}

@Composable
private fun BoxScope.StageFront(chapter: RecapChapter, report: RecapReport, frame: Frame, look: Int?, reduced: Boolean, photo: String?) {
    val density = LocalDensity.current
    fun at(place: Place) = with(density) {
        Modifier.align(AbsoluteAlignment.TopLeft)
            .absoluteOffset((place.x - place.size / 2f).toDp(), (place.y - place.size / 2f).toDp())
            .size(place.size.toDp())
    }
    val enter = fadeIn(tween(420, if (reduced) 0 else 260))
    AnimatedVisibility(chapter == RecapChapter.Clock, at(Place(frame.cx, frame.cy, frame.unit * 0.32f)), enter = enter, exit = fadeOut(tween(160))) {
        val shown = (if (look != null) report.hours[look.coerceAtMost(23)].standout else report.peak?.standout)?.thumbnailUrl
        Crossfade(shown, animationSpec = tween(180), label = "hour") { url ->
            if (url != null) Artwork(url.resize(500, 500), Modifier.fillMaxSize(), CoverShape, hairline = false, scaleCorners = false)
        }
    }
    if (photo != null) {
        AnimatedVisibility(chapter == RecapChapter.Artist, at(RecapStage.artistPhoto(frame)), enter = enter, exit = fadeOut(tween(160))) {
            Artwork(photo.resize(1440, 1440), Modifier.fillMaxSize(), CircleShape, placeholder = Icons.Rounded.Person, hairline = false, scaleCorners = false)
        }
    }
}

@Composable
private fun WordsPane(
    chapter: RecapChapter,
    words: Words,
    minutes: Long?,
    voice: RecapVoice,
    reduced: Boolean,
    steady: Boolean,
    centered: Boolean,
    modifier: Modifier,
) {
    val rise = with(LocalDensity.current) { 18.dp.roundToPx() }
    AnimatedContent(
        targetState = chapter to words,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = if (centered) Alignment.CenterStart else Alignment.TopStart,
        contentKey = { it.first to (if (steady) Unit else it.second.head) },
        transitionSpec = {
            val moved = initialState.first != targetState.first
            if (reduced || !moved) fadeIn(tween(120)) togetherWith fadeOut(tween(80))
            else (fadeIn(tween(420, 200)) + slideInVertically(tween(520, 200, StatsEase)) { rise }) togetherWith fadeOut(tween(120))
        },
        label = "words",
    ) { (_, text) ->
        Column(Modifier.fillMaxWidth()) {
            val style = LiquidTypography.largeTitle.copy(color = Ink, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, lineHeight = 1.08.em())
            val head = if (minutes != null && !reduced) countedHead(minutes, voice) else text.head
            BasicText(
                text = head,
                style = style,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 44.sp, stepSize = 2.sp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 104.dp),
            )
            text.lines.forEachIndexed { i, line ->
                Text(
                    line,
                    color = Ink.copy(alpha = if (i == 0) 0.86f else 0.66f),
                    style = if (i == 0) LiquidTypography.title3 else LiquidTypography.callout,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (i == 0) 10.dp else 6.dp),
                )
            }
        }
    }
}

private fun Double.em() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

@Composable
private fun countedHead(minutes: Long, voice: RecapVoice): String {
    val value = remember { Animatable(0f) }
    LaunchedEffect(minutes) {
        delay(240)
        value.animateTo(1f, tween(1300, easing = StatsEase))
    }
    return voice.minuteCount((minutes * value.value.toDouble()).toLong())
}
