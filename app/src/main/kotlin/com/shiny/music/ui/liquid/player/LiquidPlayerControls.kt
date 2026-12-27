package com.shiny.music.ui.liquid.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.shiny.music.ui.theme.pressScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.shiny.music.R
import com.shiny.music.constants.PlayerShowRemainingTimeKey
import com.shiny.music.ui.liquid.LiquidIcons
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.appearance.LocalShinyAppearance
import com.shiny.music.utils.rememberPreference
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** White at the three intensities the Now Playing controls use. */
internal object NowPlayingInk {
    val primary = Color(0xFFF5F5F7)
    val secondary = Color.White.copy(alpha = 0.62f)
    val tertiary = Color.White.copy(alpha = 0.38f)
    val track = Color.White.copy(alpha = 0.22f)
}

internal fun formatTime(ms: Long): String {
    if (ms < 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * The progress bar. A thin capsule at rest that swells and brightens while it is held,
 * dragged relative to where the finger went down — so grabbing it never makes the song
 * jump — and committed on release.
 *
 * Position arrives as a provider and is read only while drawing, so the bar repaints on
 * every tick without recomposing anything; the time labels recompose once a second.
 */
@Composable
fun LiquidScrubber(
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val soft = LocalShinyAppearance.current.softPlayer
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val swell = remember { Animatable(0f) }

    val elapsedSeconds by remember(durationProvider, positionProvider) {
        derivedStateOf {
            val d = durationProvider().coerceAtLeast(1L)
            val p = scrubFraction?.let { (it * d).toLong() } ?: positionProvider()
            p / 1000L
        }
    }
    val totalSeconds by remember(durationProvider) { derivedStateOf { durationProvider() / 1000L } }
    var glide by remember { mutableStateOf<Float?>(null) }
    val lyricBars = if (preview || !LyricsFx.shapedBar) null else rememberLyricBars(totalSeconds * 1000L)

    Column(modifier) {
        if (!preview && enabled && totalSeconds in 45L..1200L) {
            BestPartControl(totalSeconds * 1000L, positionProvider, onSeek) { glide = it }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .scrubGesture(
                    enabled = !preview && enabled && durationProvider() > 0L,
                    startFraction = {
                        (positionProvider().toFloat() / durationProvider().coerceAtLeast(1L)).coerceIn(0f, 1f)
                    },
                    onStart = { scope.launch { swell.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 700f)) } },
                    onFraction = { f ->
                        if (scrubFraction == null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scrubFraction = f
                    },
                    onEnd = { committed, f ->
                        if (committed) onSeek((f * durationProvider()).toLong())
                        scrubFraction = null
                        scope.launch { swell.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .graphicsLayer {
                        val s = 1f + 0.035f * swell.value
                        scaleX = s
                    }
            ) {
                val s = swell.value
                val h = (7.dp.toPx() + 5.dp.toPx() * s)
                val top = (size.height - h) / 2f
                val d = durationProvider().coerceAtLeast(1L)
                val f = scrubFraction ?: glide ?: if (d <= 1L) 0f else (positionProvider().toFloat() / d).coerceIn(0f, 1f)
                if (lyricBars != null) {
                    val slot = size.width / lyricBars.size
                    val bar = slot * 0.56f
                    val floor = 3.dp.toPx()
                    val played = Color.White.copy(alpha = 0.78f + 0.22f * s)
                    val track = if (soft) SoftInk.track else NowPlayingInk.track
                    lyricBars.forEachIndexed { i, value ->
                        val tall = floor + (size.height - floor) * value * (0.82f + 0.18f * s)
                        val x = i * slot + (slot - bar) / 2f
                        val y = (size.height - tall) / 2f
                        val radius = CornerRadius(bar / 2f)
                        drawRoundRect(track, Offset(x, y), Size(bar, tall), radius)
                        val lit = (size.width * f - x).coerceIn(0f, bar)
                        if (lit > 0f) clipRect(x, 0f, x + lit, size.height) { drawRoundRect(played, Offset(x, y), Size(bar, tall), radius) }
                    }
                    return@Canvas
                }
                drawRoundRect(
                    color = if (soft) SoftInk.track else NowPlayingInk.track,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(h / 2f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = if (soft) 0.88f + 0.12f * s else 0.68f + 0.32f * s),
                    topLeft = Offset(0f, top),
                    size = Size((size.width * f).coerceAtLeast(h), h),
                    cornerRadius = CornerRadius(h / 2f),
                )
                if (s > 0f && size.width >= h) {
                    val thumb = Offset((size.width * f).coerceIn(h / 2, size.width - h / 2), size.height / 2)
                    drawCircle(Color.White, radius = 7.dp.toPx() * s.coerceAtMost(1f), center = thumb)
                }
            }
        }
        // Tapping the times switches the right one between the time left and the song's length.
        // the soft look shows the song's length on the right until the times are tapped
        var showRemaining by rememberPreference(PlayerShowRemainingTimeKey, defaultValue = !soft)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (preview) {
                        Modifier
                    } else {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showRemaining = !showRemaining },
                        )
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val remaining = (totalSeconds - elapsedSeconds).coerceAtLeast(0L)
            Text(
                text = formatTime(elapsedSeconds * 1000L),
                style = if (soft) SoftTimeStyle else TimeStyle,
                color = if (soft) SoftInk.time else NowPlayingInk.secondary,
                modifier = Modifier.weight(1f),
            )
            if (!preview) {
                AudioQualityIndicator(
                    modifier = Modifier.weight(2.8f),
                    style = if (soft) SoftTimeStyle else TimeStyle,
                    tint = if (soft) SoftInk.time else NowPlayingInk.secondary,
                )
            }
            Text(
                text = when {
                    totalSeconds <= 0 -> "–:––"
                    showRemaining -> "-" + formatTime(remaining * 1000L)
                    else -> formatTime(totalSeconds * 1000L)
                },
                style = if (soft) SoftTimeStyle else TimeStyle,
                color = if (soft) SoftInk.time else NowPlayingInk.secondary,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}

@Composable
private fun rememberLyricBars(durationMs: Long): FloatArray? {
    val lyrics = com.shiny.music.LocalPlayerConnection.current?.currentLyrics?.collectAsState(initial = null)?.value?.lyrics
    return androidx.compose.runtime.produceState<FloatArray?>(null, lyrics, durationMs) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val raw = lyrics?.trim()
            if (raw == null || !raw.startsWith("[")) null
            else runCatching {
                val entries = com.shiny.music.lyrics.LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }.sortedBy { it.time }
                lyricProfile(buildTimeline(entries), durationMs, 64)
            }.getOrNull()
        }
    }.value
}

private val TimeStyle = LiquidTypography.caption1.copy(
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
    fontSize = 12.sp,
)

private val SoftTimeStyle = LiquidTypography.caption1.copy(
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    fontSize = 13.sp,
)

/**
 * The system media volume, as a slider. Follows hardware-key changes through the
 * platform's volume broadcast so the thumb never disagrees with the device.
 */
@Composable
fun LiquidVolumeSlider(
    modifier: Modifier = Modifier,
) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val soft = LocalShinyAppearance.current.softPlayer
    val speakerTint = if (soft) SoftInk.icon else NowPlayingInk.secondary
    if (preview) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = speakerTint, modifier = Modifier.size(18.dp))
            Canvas(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .padding(horizontal = 10.dp),
            ) {
                val h = 6.dp.toPx()
                val top = (size.height - h) / 2f
                drawRoundRect(NowPlayingInk.track, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2f))
                drawRoundRect(Color.White.copy(alpha = 0.68f), Offset(0f, top), Size((size.width * 0.66f).coerceAtLeast(h), h), CornerRadius(h / 2f))
            }
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = speakerTint, modifier = Modifier.size(18.dp))
        }
        return
    }
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var systemFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max)
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val swell = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    systemFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val shown = dragFraction ?: systemFraction

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = speakerTint, modifier = Modifier.size(18.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .padding(horizontal = 10.dp)
                .scrubGesture(
                    enabled = true,
                    startFraction = { dragFraction ?: systemFraction },
                    onStart = { scope.launch { swell.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 700f)) } },
                    onFraction = { fraction ->
                        val previous = ((dragFraction ?: systemFraction) * max).roundToInt()
                        dragFraction = fraction
                        val target = (fraction * max).roundToInt()
                        if (target != previous) {
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                        }
                    },
                    onEnd = { _, _ ->
                        if (dragFraction != null) {
                            systemFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                        }
                        dragFraction = null
                        scope.launch { swell.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val s = swell.value
                val h = 6.dp.toPx() + 6.dp.toPx() * s
                val top = (size.height - h) / 2f
                drawRoundRect(if (soft) SoftInk.track else NowPlayingInk.track, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2f))
                drawRoundRect(
                    Color.White.copy(alpha = if (soft) 0.88f + 0.12f * s else 0.68f + 0.32f * s),
                    Offset(0f, top),
                    Size((size.width * shown).coerceAtLeast(h), h),
                    CornerRadius(h / 2f),
                )
            }
        }
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = speakerTint, modifier = Modifier.size(18.dp))
    }
}

/** Lyrics · output device · queue — the row under the volume slider. */
@Composable
fun NowPlayingUtilityRow(
    lyricsActive: Boolean,
    queueActive: Boolean,
    onLyrics: () -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
    onLyricsLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            UtilityButton(LiquidIcons.Lyrics, stringResource(R.string.lyrics), lyricsActive, onLyrics, onLyricsLongClick)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            UtilityButton(LiquidIcons.Output, stringResource(R.string.liquid_audio_output), false, onOutput)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            UtilityButton(LiquidIcons.Queue, stringResource(R.string.queue), queueActive, onQueue)
        }
    }
}

@Composable
internal fun UtilityButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val interaction = remember { MutableInteractionSource() }
    val idleTint = if (LocalShinyAppearance.current.softPlayer) SoftInk.icon else NowPlayingInk.secondary
    val activeness by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "utilityActive",
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(interaction, 0.94f)
            .then(
                if (preview) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
            )
            .semantics {
                role = Role.Button
                contentDescription = label
                selected = active
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .graphicsLayer {
                    alpha = activeness
                    val s = 0.6f + 0.4f * activeness
                    scaleX = s
                    scaleY = s
                }
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = androidx.compose.ui.graphics.lerp(idleTint, Color(0xFF1C1C1E), activeness),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun Grabber(modifier: Modifier = Modifier) {
    val alternate = LocalShinyAppearance.current.softPlayer
    Box(
        modifier
            .width(if (alternate) 100.dp else 38.dp)
            .height(if (alternate) 8.dp else 5.dp)
            .background(Color.White.copy(alpha = if (alternate) 0.62f else 0.38f), CircleShape)
    )
}

@Composable
internal fun VSpace(h: Dp) = Spacer(Modifier.height(h))

/**
 * A relative horizontal scrub: nothing moves until the finger has travelled the touch
 * slop sideways, so a vertical swipe that starts on a slider still drags the player.
 */
internal fun Modifier.scrubGesture(
    enabled: Boolean,
    startFraction: () -> Float,
    onStart: () -> Unit,
    onFraction: (Float) -> Unit,
    onEnd: (committed: Boolean, fraction: Float) -> Unit,
): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onStart()
        var fraction = startFraction()
        var committed = false
        try {
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                fraction = (fraction + over / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                onFraction(fraction)
            }
            if (slop != null) {
                committed = horizontalDrag(slop.id) { change ->
                    fraction = (fraction + change.positionChange().x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onFraction(fraction)
                    change.consume()
                }
            }
        } finally {
            onEnd(committed, fraction)
        }
    }
}
