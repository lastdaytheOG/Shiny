package com.shiny.music.ui.liquid.player

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.ui.liquid.*
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.theme.pressScale

@Composable
internal fun PlayerShortcuts(
    controlsEnabled: Boolean,
    onShare: () -> Unit,
    onPlaylist: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val repeatMode by connection.repeatMode.collectAsState()
    val shuffle by connection.shuffleModeEnabled.collectAsState()
    val ms = if (rememberReducedMotion() || !CustomizeLook.animations) 0 else 210
    val interaction = remember { MutableInteractionSource() }
    val share = androidx.compose.ui.res.stringResource(com.shiny.music.R.string.share)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .clickable(interaction, rememberRowHighlight(), role = Role.Button, onClick = onShare)
            .padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(LiquidIcons.Share, null, tint = Liquid.colors.label, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(6.dp))
            Text(share, style = LiquidTypography.subheadline, color = Liquid.colors.label)
        }
        com.shiny.music.ui.component.SongMenuRule()
        MenuLine(androidx.compose.ui.res.stringResource(com.shiny.music.R.string.add_to_an_playlist),
            Icons.AutoMirrored.Rounded.PlaylistAdd, onClick = onPlaylist)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            PlaybackToggle("Shuffle", Icons.Rounded.Shuffle, shuffle, ms, controlsEnabled) { connection.setShuffle(it) }
            PlaybackToggle("Repeat", Icons.Rounded.RepeatOne, repeatMode == Player.REPEAT_MODE_ONE, ms, controlsEnabled) {
                connection.setRepeat(if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF)
            }
        }
    }
}

@Composable
internal fun PlayerUtilities(onEdit: () -> Unit, onDismiss: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val ms = if (rememberReducedMotion() || !CustomizeLook.animations) 0 else 210
    val timer = runCatching { connection.service.sleepTimer }.getOrNull()
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth()) {
        com.shiny.music.ui.component.SongMenuRule()
        if (timer != null) {
            var choosing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            fun select(minutes: Int) {
                if (minutes == 0) timer.clear() else timer.start(minutes)
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onDismiss()
            }
            MenuLine("Sleep timer", Icons.Rounded.Bedtime, detail = timerLabel(timer.triggerTime, timer.pauseWhenSongEnd),
                forward = !choosing, active = choosing) { choosing = !choosing }
            AnimatedVisibility(choosing, enter = expandVertically(tween(ms)) + fadeIn(tween(ms)),
                exit = shrinkVertically(tween(ms)) + fadeOut(tween(ms))) {
                Column {
                    listOf(15, 30, 45, 60).chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { minutes ->
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Liquid.colors.tertiaryFill)
                                    .clickable(role = Role.Button) { select(minutes) }.heightIn(min = 48.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text("$minutes min", style = LiquidTypography.headline, color = Liquid.colors.label)
                                }
                            }
                        }
                    }
                    MenuLine("End of song", Icons.Rounded.MusicNote, active = timer.pauseWhenSongEnd) { select(-1) }
                    if (timer.isActive) MenuLine("Turn off timer", Icons.Rounded.TimerOff, destructive = true) { select(0) }
                }
            }
        }
        MenuLine("Edit player", Icons.Rounded.Tune) { onDismiss(); onEdit() }
    }
}

@Composable
private fun RowScope.PlaybackToggle(label: String, icon: ImageVector, active: Boolean, ms: Int, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val fill by animateColorAsState(if (active) colors.accent else colors.tertiaryFill, tween(ms), label = "modeFill")
    val ink by animateColorAsState(if (!enabled) colors.tertiaryLabel else if (active) colors.onAccent else colors.label, tween(ms), label = "modeInk")
    Column(
        Modifier.weight(1f).then(if (ms > 0) Modifier.pressScale(interaction, 0.96f) else Modifier)
            .clip(RoundedCornerShape(16.dp)).background(fill)
            .toggleable(active, enabled = enabled, interactionSource = interaction, indication = null, role = Role.Switch) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onChange(it)
            }.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
        Text(label, style = LiquidTypography.subheadline, color = ink)
    }
}

@Composable
private fun MenuLine(
    label: String,
    icon: ImageVector,
    detail: String? = null,
    forward: Boolean = false,
    active: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Liquid.colors
    val tint = if (destructive) Color(0xFFFF453A) else if (active) colors.accent else colors.label
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).pressScale(interaction, 0.985f).clip(RoundedCornerShape(14.dp))
            .clickable(interaction, rememberRowHighlight(), role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(label, style = LiquidTypography.body, color = tint)
            if (detail != null) Text(detail, style = LiquidTypography.footnote, color = colors.secondaryLabel)
        }
        if (forward) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.tertiaryLabel, modifier = Modifier.size(18.dp))
    }
}

private fun timerLabel(triggerTime: Long, endOfSong: Boolean): String? = when {
    endOfSong -> "End of song"
    triggerTime > 0 -> "${((triggerTime - System.currentTimeMillis() + 59_999L) / 60_000L).coerceAtLeast(1)} min left"
    else -> null
}
