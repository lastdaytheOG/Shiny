package com.shiny.music.ui.liquid.preview

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.utils.isLocalMediaId
import com.shiny.music.models.MediaMetadata
import com.shiny.music.preview.PreviewPhase
import com.shiny.music.preview.PreviewProblem
import com.shiny.music.ui.component.LocalFloatingSongMenu
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.component.Material3MenuItemData
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalOffline
import com.shiny.music.ui.liquid.NowPlayingBars
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.utils.makeTimeString
import kotlinx.coroutines.delay

@Composable
fun StopPreviewWithMenu(songId: String) {
    val control = LocalPlayerConnection.current?.service?.preview?.control ?: return
    val menu = LocalMenuState.current
    LaunchedEffect(menu.isVisible) { if (!menu.isVisible) control.stop(songId) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { control.stop(songId) }
    DisposableEffect(control, songId) { onDispose { control.stop(songId) } }
}

fun previewMenuItem(song: MediaMetadata, onPlayFull: () -> Unit) =
    Material3MenuItemData(customComposable = { PreviewRow(song, onPlayFull) })

@Composable
private fun PreviewRow(song: MediaMetadata, onPlayFull: () -> Unit) {
    val control = LocalPlayerConnection.current?.service?.preview?.control ?: return
    val state by control.state.collectAsStateWithLifecycle()
    val mine = state?.takeIf { it.songId == song.id }
    val offline = LocalOffline.current
    val missing = offline != null && offline.ready && song.id !in offline.ids && !song.id.isLocalMediaId()
    val open = mine != null && mine.phase != PreviewPhase.Failed
    val live = mine?.phase == PreviewPhase.Playing || mine?.phase == PreviewPhase.Paused

    val colors = Liquid.colors
    val floating = LocalFloatingSongMenu.current
    val still = rememberReducedMotion() || !CustomizeLook.animations
    val haptic = LocalHapticFeedback.current
    fun ms(value: Int) = if (still) 0 else value
    val ink = if (missing) colors.label.copy(alpha = 0.35f) else colors.label
    val titleStyle = if (floating) LiquidTypography.body else TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val noteStyle = if (floating) LiquidTypography.footnote else TextStyle(fontSize = 12.sp)
    val glyph = if (floating) 22.dp else 20.dp

    var left by remember { mutableIntStateOf(0) }
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(mine?.phase, mine?.lengthMs, still) {
        val length = mine?.lengthMs ?: 0L
        if (!live || length <= 0L) {
            left = 0
            progress.floatValue = 0f
            return@LaunchedEffect
        }
        do {
            val played = control.playedMs().coerceIn(0L, length)
            progress.floatValue = played.toFloat() / length
            left = ((length - played + 999) / 1000).toInt()
            if (still) delay(500) else withFrameNanos { }
        } while (mine?.phase == PreviewPhase.Playing)
    }

    val title = stringResource(
        when (mine?.phase) {
            PreviewPhase.Preparing -> R.string.preview_loading
            PreviewPhase.Playing -> R.string.preview_playing
            PreviewPhase.Paused -> R.string.preview_paused
            else -> R.string.preview_song
        },
    )
    val note = when {
        mine?.phase == PreviewPhase.Failed -> stringResource(
            when (mine.problem) {
                PreviewProblem.Offline -> R.string.preview_offline
                PreviewProblem.InCall -> R.string.preview_call
                else -> R.string.preview_unavailable
            },
        )
        missing && mine == null -> stringResource(R.string.preview_offline)
        else -> null
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = rememberRowHighlight(),
                    enabled = !missing || live,
                    role = Role.Button,
                    onClickLabel = stringResource(
                        when (mine?.phase) {
                            PreviewPhase.Playing -> R.string.preview_pause
                            PreviewPhase.Paused -> R.string.preview_resume
                            else -> R.string.preview_song
                        },
                    ),
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    if (live) control.toggle() else if (!open) control.start(song)
                }
                .heightIn(min = 50.dp)
                .padding(start = 12.dp, end = 12.dp, top = if (floating) 9.dp else 14.dp, bottom = if (floating) 9.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(glyph), contentAlignment = Alignment.Center) {
                Crossfade(mine?.phase?.takeIf { it != PreviewPhase.Failed }, animationSpec = tween(ms(170)), label = "previewGlyph") { phase ->
                    when (phase) {
                        PreviewPhase.Preparing -> CircularProgressIndicator(Modifier.size(glyph - 3.dp), color = colors.accent, strokeWidth = 2.dp)
                        PreviewPhase.Playing -> Icon(Icons.Rounded.Pause, null, tint = colors.accent, modifier = Modifier.size(glyph))
                        PreviewPhase.Paused -> Icon(Icons.Rounded.PlayArrow, null, tint = colors.accent, modifier = Modifier.size(glyph))
                        else -> Icon(Icons.Rounded.Headphones, null, tint = ink, modifier = Modifier.size(glyph))
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(
                        targetState = title,
                        transitionSpec = { fadeIn(tween(ms(160))) togetherWith fadeOut(tween(ms(100))) },
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f, fill = false),
                        label = "previewTitle",
                    ) { text -> Text(text, style = titleStyle, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    if (live) {
                        Text(
                            makeTimeString(left * 1000L),
                            style = titleStyle.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Normal),
                            color = colors.secondaryLabel,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                if (note != null) {
                    Text(
                        note,
                        style = noteStyle,
                        color = colors.secondaryLabel,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            AnimatedVisibility(open, enter = fadeIn(tween(ms(170))), exit = fadeOut(tween(ms(140)))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NowPlayingBars(
                        playing = mine?.phase == PreviewPhase.Playing && !still,
                        color = colors.accent,
                        modifier = Modifier.padding(start = 10.dp).size(13.dp),
                    )
                    Box(Modifier.padding(start = 14.dp).size(24.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .requiredSize(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    control.stop(song.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.preview_stop), tint = colors.secondaryLabel, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(ms(230), easing = FastOutSlowInEasing)) + fadeIn(tween(ms(170), delayMillis = ms(50))),
            exit = shrinkVertically(tween(ms(200), easing = FastOutSlowInEasing)) + fadeOut(tween(ms(140))),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp)) {
                val track = colors.fill
                val accent = colors.accent
                Spacer(
                    Modifier
                        .padding(start = glyph + 14.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val round = CornerRadius(size.height / 2f)
                            drawRoundRect(track, cornerRadius = round)
                            drawRoundRect(accent, size = Size(size.width * progress.floatValue, size.height), cornerRadius = round)
                        },
                )
                Box(
                    Modifier
                        .padding(start = glyph + 4.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onPlayFull)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        stringResource(R.string.preview_full),
                        style = titleStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
