package com.shiny.music.ui.liquid.sessions

import android.widget.Toast
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import com.shiny.music.LocalDatabase
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.extensions.metadata
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.playback.queues.ListQueue
import com.shiny.music.playback.queues.Queue
import com.shiny.music.sessions.SessionNotice
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.component.Material3MenuItemData
import com.shiny.music.ui.component.MenuState
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.player.NowPlayingInk
import com.shiny.music.ui.theme.pressScale

internal object SessionsSheetState {
    var showing by mutableIntStateOf(0)
    var limit by mutableIntStateOf(0)
}

fun MenuState.showSessions() = show { ListeningSessionsSheet(onDismiss = ::dismiss) }

fun PlayerConnection.playInNewSession(queue: Queue, title: String? = null) {
    service.sessions.control.start(queue, title)
}

fun PlayerConnection.startSession(item: MediaItem) =
    playInNewSession(ListQueue(title = item.metadata?.title, items = listOf(item)), item.metadata?.title)

fun startSessionItem(onClick: () -> Unit) = sessionItem(R.string.sessions_start_new, onClick)

fun playInNewSessionItem(onClick: () -> Unit) = sessionItem(R.string.sessions_play_in_new, onClick)

fun listeningSessionsItem(onClick: () -> Unit) = sessionItem(R.string.sessions_title, onClick)

private fun sessionItem(label: Int, onClick: () -> Unit) = Material3MenuItemData(
    title = { Text(stringResource(label)) },
    icon = { Icon(Icons.Rounded.Layers, null) },
    onClick = onClick,
)

@Composable
internal fun SessionsButton(modifier: Modifier = Modifier) {
    val database = LocalDatabase.current
    val menu = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val count by remember(database) { database.sessionDao.countFlow() }.collectAsStateWithLifecycle(0)
    val interaction = remember { MutableInteractionSource() }
    val label = if (count > 1) stringResource(R.string.sessions_open, count) else stringResource(R.string.sessions_title)
    fun open() {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        menu.showSessions()
    }
    Box(modifier.size(width = if (count > 1) 48.dp else 36.dp, height = 24.dp), contentAlignment = Alignment.CenterEnd) {
        Row(
            Modifier
                .requiredHeight(48.dp)
                .pressScale(interaction, 0.92f)
                .clickable(interaction, null, role = Role.Button) { open() }
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                    onClick { open(); true }
                }
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (count > 1) {
                Text(
                    "$count",
                    style = LiquidTypography.caption1.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                    color = NowPlayingInk.secondary,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            Icon(Icons.Rounded.Layers, null, tint = NowPlayingInk.primary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun SessionNotices() {
    val control = LocalPlayerConnection.current?.service?.sessions?.control ?: return
    val menu = LocalMenuState.current
    val context = LocalContext.current
    LaunchedEffect(control, menu) {
        control.notices.collect { notice ->
            val text = when (notice) {
                is SessionNotice.Limit -> {
                    SessionsSheetState.limit = notice.limit
                    if (SessionsSheetState.showing == 0) menu.showSessions()
                    return@collect
                }
                SessionNotice.Ready -> if (SessionsSheetState.showing > 0) return@collect else R.string.sessions_ready
                SessionNotice.Together -> R.string.sessions_together
                SessionNotice.NothingOffline -> R.string.sessions_nothing_offline
                SessionNotice.Gone -> R.string.sessions_gone
                SessionNotice.Failed -> R.string.sessions_failed
                SessionNotice.NotStarted -> R.string.sessions_start_failed
                SessionNotice.Pinned -> R.string.sessions_close_pinned
                SessionNotice.Started -> R.string.sessions_started
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}
