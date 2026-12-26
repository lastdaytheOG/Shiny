package com.shiny.music.export

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick as onAccessibilityClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.ui.component.menuSurface
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidSegmentedControl
import com.shiny.music.ui.liquid.LiquidSwitch
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.liquidPanel
import com.shiny.music.ui.theme.pressScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object RingtoneStudio {
    internal var request by mutableStateOf<AudioExporter.Request?>(null)
        private set

    fun open(request: AudioExporter.Request) {
        this.request = request
    }

    internal fun close() {
        request = null
    }
}

private enum class RingtoneUse(
    @StringRes val label: Int,
    @StringRes val action: Int,
    @StringRes val done: Int,
    val type: Int,
    val flag: String,
    val folder: String,
) {
    Ringtone(
        R.string.ringtone_use_ringtone, R.string.ringtone_set_ringtone, R.string.ringtone_done_ringtone,
        RingtoneManager.TYPE_RINGTONE, MediaStore.Audio.Media.IS_RINGTONE, Environment.DIRECTORY_RINGTONES,
    ),
    Notification(
        R.string.ringtone_use_notification, R.string.ringtone_set_notification, R.string.ringtone_done_notification,
        RingtoneManager.TYPE_NOTIFICATION, MediaStore.Audio.Media.IS_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS,
    ),
    Alarm(
        R.string.ringtone_use_alarm, R.string.ringtone_set_alarm, R.string.ringtone_done_alarm,
        RingtoneManager.TYPE_ALARM, MediaStore.Audio.Media.IS_ALARM, Environment.DIRECTORY_ALARMS,
    ),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingtoneStudioHost() {
    val request = RingtoneStudio.request ?: return
    val colors = Liquid.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = RingtoneStudio::close,
        sheetState = sheet,
        containerColor = menuSurface(),
        contentColor = colors.label,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        scrimColor = Color.Black.copy(alpha = 0.5f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(38.dp, 5.dp).background(colors.label.copy(alpha = 0.34f), CircleShape))
            }
        },
    ) {
        RingtonePage(request) {
            scope.launch { sheet.hide() }.invokeOnCompletion { RingtoneStudio.close() }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun RingtonePage(request: AudioExporter.Request, onDone: () -> Unit) {
    val context = LocalContext.current
    val colors = Liquid.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val connection = LocalPlayerConnection.current

    var attempt by remember { mutableIntStateOf(0) }
    var duration by remember { mutableFloatStateOf(0f) }
    var wantedLength by remember { mutableFloatStateOf(30f) }
    var start by remember { mutableFloatStateOf(0f) }
    var at by remember { mutableFloatStateOf(0f) }
    var levels by remember { mutableStateOf<FloatArray?>(null) }
    var source by remember { mutableStateOf<File?>(null) }
    var chosen by remember { mutableStateOf(false) }
    var fade by remember { mutableStateOf(true) }
    var use by remember { mutableStateOf(RingtoneUse.Ringtone) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val rise = remember { Animatable(0f) }

    val length = ringtoneLength(wantedLength, duration)
    val ready = duration >= RINGTONE_MIN_SECONDS

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }
    val resumeMusic = remember { booleanArrayOf(false) }

    fun play(from: Float) {
        if (connection?.isPlaying?.value == true) {
            resumeMusic[0] = true
            connection.pause()
        }
        note = null
        at = 0f
        player.seekTo((from * 1000).toLong())
        player.volume = if (fade) 0f else 1f
        player.play()
    }

    fun choose(next: Float, listen: Boolean) {
        chosen = true
        start = ringtoneStart(next, length, duration)
        if (listen) play(start)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED
                buffering = p.playWhenReady && p.playbackState == Player.STATE_BUFFERING
                if (p.duration > 0) duration = p.duration / 1000f
            }

            override fun onPlayerError(error: PlaybackException) {
                if (source == null) loadError = context.getString(R.string.ringtone_load_failed)
                else note = context.getString(R.string.ringtone_preview_failed)
            }
        }
        player.addListener(listener)
        onDispose {
            player.release()
            if (resumeMusic[0]) connection?.play()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    LaunchedEffect(request.songId, attempt) {
        loadError = null
        try {
            val audio = AudioExporter.openRingtoneAudio(context, request)
            player.setMediaSource(ProgressiveMediaSource.Factory(audio.factory).createMediaSource(
                MediaItem.Builder().setUri(audio.uri).setCustomCacheKey(audio.key).build(),
            ))
            player.prepare()
            val file = AudioExporter.copyRingtoneAudio(context, audio)
            source = file
            val found = AudioExporter.ringtoneLevels(file)
            levels = found
            if (!chosen) start = ringtoneStart(loudestStart(found, length), length, maxOf(duration, found.size / RINGTONE_LEVELS_PER_SECOND.toFloat()))
            rise.animateTo(1f, tween(420))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: context.getString(R.string.ringtone_load_failed)
        }
    }

    LaunchedEffect(playing, start, length, fade) {
        if (!playing) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val now = player.currentPosition / 1000f - start
            at = now.coerceIn(0f, length)
            player.volume = ringtoneVolume(at, length, fade)
            if (now >= length || now < -0.5f) {
                at = 0f
                player.seekTo((start * 1000).toLong())
            }
        }
    }

    val finish: () -> Unit = {
        val file = source
        if (file != null && !saving) {
            saving = true
            note = null
            player.pause()
            scope.launch {
                try {
                    val clip = AudioExporter.makeRingtoneClip(file, request.title, start, length, fade)
                    val uri = saveClip(context, clip, request.title, use)
                    clip.delete()
                    RingtoneManager.setActualDefaultRingtoneUri(context, use.type, uri)
                    Toast.makeText(context, use.done, Toast.LENGTH_SHORT).show()
                    onDone()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    timber.log.Timber.tag("Ringtone").w(e, "Could not set the ringtone")
                    note = e.message?.takeIf { e !is SecurityException } ?: context.getString(R.string.ringtone_set_failed)
                }
                saving = false
            }
        }
    }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.System.canWrite(context)) finish() else note = context.getString(R.string.ringtone_needs_permission)
    }
    val begin: () -> Unit = {
        if (Settings.System.canWrite(context)) finish()
        else runCatching {
            allow.launch(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri()))
        }.onFailure { note = context.getString(R.string.ringtone_needs_permission) }
    }
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else note = context.getString(R.string.ringtone_needs_storage)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(model = request.thumbnailUrl, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(58.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(request.title, style = LiquidTypography.title3, color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(request.artist, style = LiquidTypography.subheadline, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        val failure = loadError
        if (failure != null && source == null) {
            Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failure, style = LiquidTypography.subheadline, color = colors.secondaryLabel, textAlign = TextAlign.Center)
                LiquidButton(stringResource(R.string.ringtone_try_again), { attempt++ }, Modifier.padding(top = 16.dp), height = 44.dp)
            }
            return@Column
        }

        Spacer(Modifier.height(22.dp))
        WaveStrip(
            levels = levels,
            rise = { rise.value },
            start = { start },
            at = { if (playing) at else -1f },
            length = length,
            duration = duration,
            enabled = ready && !saving,
            onGrab = {
                chosen = true
                player.pause()
            },
            onMove = { next ->
                val before = start.toInt()
                start = ringtoneStart(next, length, duration)
                if (start.toInt() != before) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            },
            onDrop = { play(start) },
        )
        Spacer(Modifier.height(14.dp))
        SongOverview(levels, { rise.value }, { start }, length, duration, ready && !saving) { choose(it, listen = true) }

        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NudgeButton("\u2212\u00A00.5", stringResource(R.string.ringtone_earlier), ready && !saving) { choose(start - 0.5f, listen = true) }
            PreviewButton(playing, buffering || !ready, enabled = !saving) {
                if (playing) player.pause() else {
                    chosen = true
                    play(start)
                }
            }
            NudgeButton("+\u00A00.5", stringResource(R.string.ringtone_later), ready && !saving) { choose(start + 0.5f, listen = true) }
        }
        Text(
            "${ringtoneClock(start)} \u2013 ${ringtoneClock(start + length)}",
            style = LiquidTypography.footnote.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
            color = colors.secondaryLabel,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )

        Spacer(Modifier.height(20.dp))
        LiquidSegmentedControl(
            items = RingtoneLengths.map { stringResource(R.string.ringtone_seconds, it.toInt()) },
            selectedIndex = RingtoneLengths.indexOf(wantedLength),
            onSelect = { index ->
                if (!saving) {
                    wantedLength = RingtoneLengths[index]
                    start = ringtoneStart(start, ringtoneLength(wantedLength, duration), duration)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Column(Modifier.fillMaxWidth().padding(top = 14.dp).liquidPanel()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    .toggleable(fade, role = Role.Switch) { fade = it }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.ringtone_fade), style = LiquidTypography.body, color = colors.label, modifier = Modifier.weight(1f))
                LiquidSwitch(checked = fade, onCheckedChange = null)
            }
        }

        Spacer(Modifier.height(14.dp))
        LiquidSegmentedControl(
            items = RingtoneUse.entries.map { stringResource(it.label) },
            selectedIndex = use.ordinal,
            onSelect = { if (!saving) use = RingtoneUse.entries[it] },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        val canSet = source != null && ready && !saving
        LiquidButton(
            text = stringResource(if (saving) R.string.ringtone_setting else use.action),
            onClick = {
                val needsStorage = Build.VERSION.SDK_INT < 29 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                if (needsStorage) storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else begin()
            },
            modifier = Modifier.fillMaxWidth(),
            tone = ButtonTone.Filled,
            height = 52.dp,
            enabled = canSet,
            containerColor = if (canSet) colors.accent else colors.tertiaryFill,
            contentColor = if (canSet) colors.onAccent else colors.tertiaryLabel,
        )
        note?.let {
            Text(
                it, style = LiquidTypography.footnote, color = colors.secondaryLabel, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

private const val WINDOW_SHARE = 0.7f

@Composable
private fun WaveStrip(
    levels: FloatArray?,
    rise: () -> Float,
    start: () -> Float,
    at: () -> Float,
    length: Float,
    duration: Float,
    enabled: Boolean,
    onGrab: () -> Unit,
    onMove: (Float) -> Unit,
    onDrop: () -> Unit,
) {
    val colors = Liquid.colors
    val grab by rememberUpdatedState(onGrab)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val seconds by rememberUpdatedState(length)
    val label = stringResource(R.string.ringtone_choose_part)
    val spoken = ringtoneClock(start())
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.panel)
            .semantics {
                contentDescription = label
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(start(), 0f..(duration - length).coerceAtLeast(0.01f))
                setProgress { target ->
                    move(target)
                    drop()
                    true
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var target = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        target = start()
                        grab()
                    },
                    onDragEnd = { drop() },
                    onDragCancel = { drop() },
                ) { change, delta ->
                    change.consume()
                    target -= delta / (size.width * WINDOW_SHARE / seconds)
                    move(target)
                }
            },
    ) {
        val window = size.width * WINDOW_SHARE
        val left = (size.width - window) / 2f
        val perSecond = window / length
        val pitch = 6.dp.toPx()
        val bar = 3.dp.toPx()
        val inset = 10.dp.toPx()
        val tallest = size.height - inset * 2 - 16.dp.toPx()
        val from = start()
        val head = at()
        val step = pitch / perSecond
        val radius = CornerRadius(14.dp.toPx())

        drawRoundRect(
            colors.accent.copy(alpha = 0.14f), Offset(left, inset / 2), Size(window, size.height - inset), radius,
        )
        val end = if (duration > 0f) duration else length
        var index = maxOf(0, ((from - left / perSecond) / step).toInt())
        while (true) {
            val time = index * step
            val x = left + (time - from) * perSecond
            if (x > size.width || time >= end) break
            val level = if (levels == null) 0f else levelBetween(levels, time, time + step) * rise()
            val tall = maxOf(bar, tallest * level)
            val inside = time >= from && time < from + length
            val heard = inside && head >= 0f && time - from <= head
            val tint = when {
                heard -> colors.accent
                inside -> colors.label.copy(alpha = 0.86f)
                else -> colors.label.copy(alpha = 0.24f)
            }
            drawRoundRect(tint, Offset(x + (pitch - bar) / 2, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar / 2))
            index++
        }
        drawRoundRect(
            colors.accent, Offset(left, inset / 2), Size(window, size.height - inset), radius, style = Stroke(2.5.dp.toPx()),
        )
        if (head >= 0f) {
            val x = left + head * perSecond
            drawRoundRect(colors.label, Offset(x - 1.dp.toPx(), inset), Size(2.dp.toPx(), size.height - inset * 2), CornerRadius(1.dp.toPx()))
        }
    }
}

@Composable
private fun SongOverview(
    levels: FloatArray?,
    rise: () -> Float,
    start: () -> Float,
    length: Float,
    duration: Float,
    enabled: Boolean,
    onJump: (Float) -> Unit,
) {
    val colors = Liquid.colors
    val jump by rememberUpdatedState(onJump)
    val seconds by rememberUpdatedState(length)
    val total by rememberUpdatedState(duration)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(enabled) {
                if (enabled) detectTapGestures { jump(it.x / size.width * total - seconds / 2) }
            },
    ) {
        val pitch = 4.dp.toPx()
        val bar = 2.dp.toPx()
        val count = (size.width / pitch).toInt()
        val step = if (duration > 0f) duration / count else 0f
        val from = start()
        repeat(count) { i ->
            val time = i * step
            val level = if (levels == null) 0f else levelBetween(levels, time, time + step) * rise()
            val tall = maxOf(bar, size.height * 0.86f * level)
            val inside = step > 0f && time + step > from && time < from + length
            drawRoundRect(
                if (inside) colors.accent else colors.label.copy(alpha = 0.26f),
                Offset(i * pitch, (size.height - tall) / 2), Size(bar, tall), CornerRadius(bar / 2),
            )
        }
    }
}

@Composable
private fun PreviewButton(playing: Boolean, waiting: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(if (playing) R.string.ringtone_stop else R.string.ringtone_play)
    Box(
        Modifier
            .size(68.dp)
            .pressScale(interaction, 0.93f)
            .clip(CircleShape)
            .background(colors.label)
            .clickable(interaction, null, enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (waiting) ActivityIndicator(color = colors.background, size = 24.dp)
        else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = colors.background, modifier = Modifier.size(34.dp))
    }
}

@Composable
private fun NudgeButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .width(76.dp)
            .height(48.dp)
            .pressScale(interaction, 0.94f)
            .clip(CircleShape)
            .background(colors.tertiaryFill)
            .clickable(interaction, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onAccessibilityClick {
                    if (enabled) onClick()
                    enabled
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = LiquidTypography.callout.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
            color = if (enabled) colors.label else colors.tertiaryLabel, maxLines = 1,
        )
    }
}

private suspend fun saveClip(context: Context, clip: File, title: String, use: RingtoneUse): Uri = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val name = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).ifBlank { "Shiny" }
    val values = ContentValues().apply {
        put(MediaStore.Audio.Media.DISPLAY_NAME, "$name.mp3")
        put(MediaStore.Audio.Media.TITLE, title.ifBlank { name })
        put(MediaStore.Audio.Media.MIME_TYPE, AudioExporter.MP3_MIME)
        put(MediaStore.Audio.Media.IS_MUSIC, false)
        put(use.flag, true)
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Audio.Media.RELATIVE_PATH, use.folder)
        } else {
            val folder = Environment.getExternalStoragePublicDirectory(use.folder).apply { mkdirs() }
            put(MediaStore.Audio.Media.DATA, File(folder, "$name-${System.currentTimeMillis()}.mp3").absolutePath)
        }
    }
    val unavailable = context.getString(R.string.ringtone_set_failed)
    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: error(unavailable)
    try {
        if (Build.VERSION.SDK_INT < 29) {
            val path = values.getAsString(MediaStore.Audio.Media.DATA)
            clip.copyTo(File(path), overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf(AudioExporter.MP3_MIME), null)
        } else {
            resolver.openOutputStream(uri)?.use { out -> clip.inputStream().use { it.copyTo(out) } } ?: error(unavailable)
        }
        uri
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}
