package com.shiny.music.ui.liquid.lockscreen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidSegmentedControl
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.ScaledPlayerViewport
import com.shiny.music.ui.liquid.customize.rememberCustomisePreviewSong
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.player.styles.rememberSyncedLines
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsSegmentedRow
import com.shiny.music.ui.liquid.settings.SettingsSliderRow
import com.shiny.music.ui.liquid.settings.SettingsSwitch
import com.shiny.music.ui.liquid.settings.SettingsToggleRow
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.rememberPreference
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditorTab(val title: String) {
    Clock("Clock"),
    Background("Background"),
    Show("Show"),
}

@Composable
fun LockScreenEditor(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val still = rememberReducedMotion() || !CustomizeLook.animations
    val song = rememberCustomisePreviewSong()
    val lines = rememberSyncedLines(song.metadata)
    var look by remember { mutableStateOf(LockScreenLook.read()) }
    var tab by rememberSaveable { mutableStateOf(EditorTab.Clock) }
    var enabled by rememberPreference(LockScreenPrefs.Enabled, false)
    var refused by rememberPreference(LockScreenPrefs.Refused, false)
    var access by remember { mutableStateOf(LockScreenGate.access(context)) }
    val allowed = access.allowed
    var asking by rememberSaveable { mutableStateOf(false) }
    var askedFor by rememberSaveable { mutableStateOf<LockStep?>(null) }
    var restricted by rememberSaveable { mutableStateOf(false) }
    val step = LockScreenPolicy.nextStep(access, refused)
    var cardStep by remember { mutableStateOf(step ?: LockStep.Notifications) }
    if (step != null && step != cardStep) cardStep = step

    fun save(next: LockScreenLook) {
        look = next
        scope.launch { context.dataStore.edit { next.write(it) } }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = LockScreenGate.access(context)
        access = now
        if (asking && now.allowed) enabled = true
        if (now.allowed) asking = false
        if (askedFor != null) {
            val next = LockScreenPolicy.nextStep(now, refused)
            restricted = askedFor == LockStep.Overlay && !now.overlay
            if (LockScreenPolicy.worthAnotherTry(askedFor, next, now)) refused = false
        }
        askedFor = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val kept = withContext(Dispatchers.IO) { keepLockPhoto(context, uri) }
            if (kept == null) Toast.makeText(context, "That photo could not be opened", Toast.LENGTH_SHORT).show()
            else save(look.copy(photo = kept, backdrop = LockBackdrop.Photo))
        }
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    val pager = rememberPagerState(initialPage = look.layout.ordinal) { LockLayout.entries.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val layout = LockLayout.entries[page]
            if (layout != look.layout) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                save(look.choose(layout))
            }
        }
    }

    val wash by animateColorAsState(lerp(song.tones.light, Color.Black, 0.45f), tween(500), label = "editorWash")
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp

    val stage: @Composable (Modifier) -> Unit = { area ->
        Column(area, horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val height = maxHeight
                val width = minOf(height * 0.468f, maxWidth * 0.74f)
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = (maxWidth - width) / 2),
                    pageSpacing = 18.dp,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val shape = RoundedCornerShape(width * 0.115f)
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(width)
                            .graphicsLayer {
                                val away = abs(pager.getOffsetDistanceInPages(page)).coerceAtMost(1f)
                                scaleX = if (still) 1f else 1f - 0.1f * away
                                scaleY = scaleX
                                alpha = 1f - 0.45f * away
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(shape)
                                .background(Color.Black)
                                .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
                                .semantics { contentDescription = LockLayout.entries[page].title },
                        ) {
                            ScaledPlayerViewport(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                                LockScreenStage(
                                    song = song,
                                    look = look.copy(layout = LockLayout.entries[page], changeWithSong = false),
                                    lines = lines,
                                    next = LockNext("The next song", song.artist, song.artwork),
                                    visible = true,
                                )
                            }
                            Spacer(
                                Modifier.matchParentSize().pointerInput(page) {
                                    detectTapGestures { at ->
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        if (pager.currentPage != page) scope.launch { pager.animateScrollToPage(page) }
                                        else tab = when {
                                            at.y < size.height * 0.36f -> EditorTab.Clock
                                            at.y > size.height * 0.66f -> EditorTab.Show
                                            else -> EditorTab.Background
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            AnimatedContent(
                LockLayout.entries[pager.currentPage].title,
                transitionSpec = { (fadeIn(tween(180)) togetherWith fadeOut(tween(120))).using(null) },
                modifier = Modifier.padding(top = 10.dp),
                label = "layoutName",
            ) { name -> Text(name, style = LiquidTypography.headline, color = Color.White) }
            Row(Modifier.padding(top = 7.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(pager.pageCount) { i ->
                    Box(Modifier.size(6.dp).background(Color.White.copy(alpha = if (pager.currentPage == i) 0.95f else 0.3f), CircleShape))
                }
            }
        }
    }

    val panel: @Composable (Modifier) -> Unit = { area ->
        Column(area) {
            LiquidSegmentedControl(
                items = EditorTab.entries.map { it.title },
                selectedIndex = tab.ordinal,
                onSelect = { tab = EditorTab.entries[it] },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            AnimatedContent(
                tab,
                transitionSpec = { (fadeIn(tween(if (still) 0 else 200)) togetherWith fadeOut(tween(if (still) 0 else 110))).using(null) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "editorTab",
            ) { shown ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = liquidBottomPadding())) {
                    when (shown) {
                        EditorTab.Clock -> ClockOptions(look, song.tones.vivid, onDraft = { change -> look = change(look) }, onCommit = { save(look) }, onSave = ::save)
                        EditorTab.Background -> BackgroundOptions(look, onDraft = { change -> look = change(look) }, onCommit = { save(look) }, onSave = ::save, onPick = pickPhoto)
                        EditorTab.Show -> ShowOptions(look, onSave = ::save) { context.startActivity(LockScreenActivity.tryIntent(context)) }
                    }
                }
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).background(
            Brush.verticalGradient(0f to wash, 0.62f to lerp(wash, Color.Black, 0.72f), 1f to Color.Black),
        ),
    ) {
        Column(Modifier.fillMaxSize().padding(top = statusBarHeight() + 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                LiquidBackButton(onClick = { navController.navigateUp() })
                Text(
                    "Lock Screen",
                    style = LiquidTypography.title2,
                    color = Color.White,
                    modifier = Modifier.padding(start = 14.dp).weight(1f).semantics { heading() },
                )
                SettingsSwitch(
                    checked = enabled && allowed,
                    onCheckedChange = { on ->
                        when {
                            !on -> {
                                enabled = false
                                asking = false
                            }
                            allowed -> enabled = true
                            else -> asking = true
                        }
                    },
                    enabled = LockScreenGate.supported,
                    modifier = Modifier.semantics { contentDescription = "Show on the lock screen" },
                )
            }
            AnimatedVisibility(
                visible = !LockScreenGate.supported || ((asking || enabled) && step != null),
                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(tween(120)),
            ) {
                val appInfo = cardStep == LockStep.Overlay && restricted
                AccessCard(
                    text = if (LockScreenGate.supported) accessText(cardStep, restricted) else "This needs Android 8.1 or newer.",
                    button = when {
                        !LockScreenGate.supported -> null
                        appInfo -> "Open App info"
                        cardStep == LockStep.PopUps -> "Open Settings"
                        else -> "Continue"
                    },
                ) {
                    askedFor = cardStep
                    val intent = if (appInfo) LockScreenGate.appSettingsIntent(context) else LockScreenGate.settingsIntent(context, cardStep)
                    runCatching { context.startActivity(intent) }
                        .onFailure { runCatching { context.startActivity(LockScreenGate.appSettingsIntent(context)) } }
                }
            }
            if (wide) {
                Row(Modifier.weight(1f).padding(top = 10.dp)) {
                    stage(Modifier.weight(0.42f).fillMaxHeight().padding(bottom = 8.dp))
                    panel(Modifier.weight(0.58f).fillMaxHeight())
                }
            } else {
                stage(Modifier.weight(0.54f).fillMaxWidth().padding(top = 12.dp))
                panel(Modifier.weight(0.46f).fillMaxWidth())
            }
        }
    }
}

private fun accessText(step: LockStep, restricted: Boolean): String = when (step) {
    LockStep.Notifications -> "Turn on notifications for Shiny. Your phone opens the lock screen player through one. Your PIN or fingerprint still guards the phone."
    LockStep.Channel -> "The “Lock screen player” notification is turned down. Turn it on and set it to high importance, so the player can open."
    LockStep.FullScreen -> "Allow full screen notifications for Shiny, so the player can fill your lock screen."
    LockStep.Overlay ->
        if (restricted) "Could not turn it on? Open App info, tap ⋮ at the top and choose “Allow restricted settings”. Then come back here."
        else "Your phone did not open the player last time. Allow “Display over other apps” for Shiny, then lock your phone to try again."
    LockStep.PopUps -> "Your phone did not open the player last time. In Settings, go to Apps › Special app access › Display pop-ups while in background, and allow Shiny. Then lock your phone to try again."
    LockStep.Xiaomi -> "Your phone has two more switches for this. Turn on “Show on Lock screen” and “Open new windows while running in the background” for Shiny."
    LockStep.Phone -> "Your phone did not open the player last time. If Shiny’s app settings have a switch for the lock screen or for opening in the background, turn it on. Then lock your phone to try again."
}

@Composable
private fun AccessCard(text: String, button: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(16.dp),
    ) {
        Text(text, style = LiquidTypography.subheadline, color = Color.White)
        if (button != null) {
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(button, style = LiquidTypography.headline, color = Color.Black) }
        }
    }
}

@Composable
private fun ClockOptions(look: LockScreenLook, cover: Color, onDraft: ((LockScreenLook) -> LockScreenLook) -> Unit, onCommit: () -> Unit, onSave: (LockScreenLook) -> Unit) {
    val shown = look.showsClock(look.layout)
    SettingsSection {
        SettingsToggleRow("Clock on ${look.layout.title}", shown, { onSave(look.showClock(look.layout, it)) }, divider = false)
    }
    if (!shown) {
        SettingsNote("Hides the time, date, battery and alarm on this layout only.", Modifier.padding(horizontal = 16.dp))
        return
    }
    SettingsSection {
        SettingsSegmentedRow("Numerals", LockClockFace.entries, look.face, { it.title }, { onSave(look.copy(face = it)) })
        SettingsSegmentedRow("Material", LockClockFill.entries, look.fill, { it.title }, { onSave(look.copy(fill = it)) })
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LockClockInk.entries.forEach { ink ->
                InkDot(ink.title, lockClockInk(look.copy(ink = ink), cover), ink == look.ink, ink == LockClockInk.Cover) { onSave(look.copy(ink = ink)) }
            }
        }
    }
    SettingsSection {
        SettingsSliderRow(
            title = "Weight",
            value = look.weight,
            onValueChange = { value -> onDraft { it.copy(weight = value) } },
            valueRange = LockScreenPrefs.WeightRange,
            onValueChangeFinished = onCommit,
            divider = look.face != LockClockFace.Classic,
        )
        AnimatedVisibility(look.face != LockClockFace.Classic) {
            SettingsSliderRow(
                title = "Height",
                value = look.stretch,
                onValueChange = { value -> onDraft { it.copy(stretch = value) } },
                valueRange = LockScreenPrefs.StretchRange,
                onValueChangeFinished = onCommit,
                divider = false,
            )
        }
    }
    SettingsSection {
        SettingsSegmentedRow("Time", LockHours.entries, look.hours, { it.title }, { onSave(look.copy(hours = it)) })
        SettingsToggleRow("Date", look.date, { onSave(look.copy(date = it)) })
        SettingsToggleRow("Battery", look.battery, { onSave(look.copy(battery = it)) })
        SettingsToggleRow("Next alarm", look.alarm, { onSave(look.copy(alarm = it)) }, divider = false)
    }
}

@Composable
private fun InkDot(name: String, color: Color, selected: Boolean, fromCover: Boolean, onClick: () -> Unit) {
    val ring by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 520f), label = "inkRing")
    Box(
        Modifier
            .size(44.dp)
            .semantics { contentDescription = name }
            .selectable(selected, remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp).graphicsLayer { alpha = ring }.border(2.dp, Liquid.colors.label, CircleShape))
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (fromCover) Brush.linearGradient(listOf(Color.White, color, lerp(color, Color.Black, 0.35f))) else Brush.linearGradient(listOf(color, color)))
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        )
    }
}

@Composable
private fun BackgroundOptions(
    look: LockScreenLook,
    onDraft: ((LockScreenLook) -> LockScreenLook) -> Unit,
    onCommit: () -> Unit,
    onSave: (LockScreenLook) -> Unit,
    onPick: () -> Unit,
) {
    val full = look.layout == LockLayout.Full
    SettingsSection {
        if (!full) {
            SettingsSegmentedRow(
                "Behind the song",
                LockBackdrop.entries,
                look.backdrop,
                { it.title },
                { if (it == LockBackdrop.Photo && look.photo.isEmpty()) onPick() else onSave(look.copy(backdrop = it)) },
            )
            if (look.backdrop == LockBackdrop.Photo && look.photo.isNotEmpty()) SettingsActionRow("Choose another photo", onPick)
        }
        SettingsSliderRow(
            title = "Dim",
            value = look.dim,
            onValueChange = { value -> onDraft { it.copy(dim = value) } },
            valueRange = LockScreenPrefs.DimRange,
            valueLabel = "${(look.dim * 100).roundToInt()}%",
            onValueChangeFinished = onCommit,
        )
        SettingsToggleRow("Moving covers", look.motion, { onSave(look.copy(motion = it)) }, divider = false)
    }
    if (look.motion) SettingsNote("Plays an album’s own moving cover when it has one.", Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun ShowOptions(look: LockScreenLook, onSave: (LockScreenLook) -> Unit, onTry: () -> Unit) {
    SettingsSection {
        SettingsToggleRow("Lyrics", look.words, { onSave(look.copy(words = it)) })
        SettingsToggleRow("Progress bar", look.progress, { onSave(look.copy(progress = it)) })
        SettingsToggleRow("Like button", look.like, { onSave(look.copy(like = it)) })
        SettingsToggleRow("Next song", look.upNext, { onSave(look.copy(upNext = it)) }, divider = false)
    }
    SettingsSection {
        SettingsToggleRow("New layout with every song", look.changeWithSong, { onSave(look.copy(changeWithSong = it)) })
        SettingsToggleRow("Keep the screen on", look.awake, { onSave(look.copy(awake = it)) }, divider = false)
    }
    SettingsSection {
        SettingsActionRow("See it full screen", onTry)
        SettingsActionRow("Reset", { onSave(LockScreenLook(layout = look.layout, photo = look.photo)) }, destructive = true, divider = false)
    }
}

private const val PhotoLongSide = 2400

private fun keepLockPhoto(context: Context, uri: Uri): String? = runCatching {
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val long = maxOf(info.size.width, info.size.height)
            if (long > PhotoLongSide) {
                val scale = PhotoLongSide.toFloat() / long
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
        }
    } else {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PhotoLongSide) sample *= 2
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) } ?: return null
    }
    val folder = File(context.filesDir, "lockscreen").apply { mkdirs() }
    val kept = File(folder, "photo-${System.currentTimeMillis()}.jpg")
    kept.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    folder.listFiles()?.filter { it.name.startsWith("photo-") && it != kept }?.forEach { it.delete() }
    kept.absolutePath
}.getOrNull()
