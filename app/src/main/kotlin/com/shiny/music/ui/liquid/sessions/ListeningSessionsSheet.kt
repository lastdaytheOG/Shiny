package com.shiny.music.ui.liquid.sessions

import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.shiny.music.LocalDatabase
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.db.entities.ListeningSessionQueueRow
import com.shiny.music.db.entities.ListeningSessionRow
import com.shiny.music.sessions.ListeningSessions
import com.shiny.music.sessions.saveSessionAsPlaylist
import com.shiny.music.sessions.sessionArtists
import com.shiny.music.sessions.toMetadata
import com.shiny.music.ui.component.Material3MenuGroup
import com.shiny.music.ui.component.Material3MenuItemData
import com.shiny.music.ui.component.TextFieldDialog
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalOffline
import com.shiny.music.ui.liquid.MoreButton
import com.shiny.music.ui.liquid.NowPlayingBars
import com.shiny.music.ui.liquid.PanelShape
import com.shiny.music.ui.liquid.SheetAtmosphereEffect
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.cachedArtworkTones
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.liquidPanel
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.utils.reportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Edge = 4.dp
private val RowArt = 56.dp
private val ActiveArt = 68.dp
private val ArtShape = RoundedCornerShape(12.dp)

private enum class Panel { Sessions, Actions, Queue }

private data class Place(val panel: Panel, val session: String?)

@Composable
fun ListeningSessionsSheet(onDismiss: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val control = remember(connection) { connection.service.sessions.control }
    val together by connection.service.together.state.collectAsStateWithLifecycle()
    val loaded by remember(database) { database.sessionDao.rows() }.collectAsStateWithLifecycle(null)
    val active by control.active.collectAsStateWithLifecycle()
    val rows = loaded.orEmpty()
    val still = rememberReducedMotion() || !CustomizeLook.animations

    DisposableEffect(Unit) {
        SessionsSheetState.showing++
        onDispose {
            SessionsSheetState.showing--
            SessionsSheetState.limit = 0
        }
    }
    LaunchedEffect(control) { control.open() }

    var panel by rememberSaveable { mutableStateOf(Panel.Sessions) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val about = rows.firstOrNull { it.session.id == chosen }
    LaunchedEffect(loaded, chosen) {
        if (loaded != null && chosen != null && about == null) {
            panel = Panel.Sessions
            chosen = null
        }
    }
    BackHandler(panel != Panel.Sessions) { panel = if (panel == Panel.Queue) Panel.Actions else Panel.Sessions }

    val live = connection.mediaMetadata.collectAsStateWithLifecycle().value
    val art = when (panel) {
        Panel.Sessions -> live?.thumbnailUrl?.takeIf { active != null }
        else -> about?.artwork
    }
    SheetAtmosphereEffect(art)

    AnimatedContent(
        targetState = Place(panel, chosen),
        contentKey = { it.panel },
        transitionSpec = {
            if (still) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (fadeIn(tween(200, delayMillis = 60)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 24 }) togetherWith fadeOut(tween(110))
        },
        label = "sessionsPanel",
    ) { place ->
        val row = rows.firstOrNull { it.session.id == place.session }
        when (place.panel) {
            Panel.Sessions -> SessionList(
                control = control,
                rows = loaded,
                active = active,
                enabled = !together.active,
                still = still,
                onMore = { chosen = it; panel = Panel.Actions },
                onDismiss = onDismiss,
            )
            Panel.Actions -> if (row != null) SessionActions(
                control = control,
                row = row,
                isActive = row.session.id == active,
                others = rows.any { it.session.id != active && !it.session.pinned },
                enabled = !together.active,
                onBack = { panel = Panel.Sessions },
                onQueue = { panel = Panel.Queue },
            )
            Panel.Queue -> if (row != null) SessionQueueView(control, row, onBack = { panel = Panel.Actions })
        }
    }
}

@Composable
private fun SessionList(
    control: ListeningSessions,
    rows: List<ListeningSessionRow>?,
    active: String?,
    enabled: Boolean,
    still: Boolean,
    onMore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Liquid.colors
    val haptic = LocalHapticFeedback.current
    val database = LocalDatabase.current
    val ready by control.ready.collectAsStateWithLifecycle()
    val closed by control.closed.collectAsStateWithLifecycle()
    val offline = LocalOffline.current
    val saved = rows.orEmpty()
    val available by produceState(emptyMap<String, Int>(), offline?.ids, saved.map { it.session.id to it.songs }) {
        val ids = offline?.takeIf { it.ready }?.ids
        value = if (ids == null) emptyMap() else withContext(Dispatchers.Default) {
            runCatching { database.sessionDao.queueMedia() }.onFailure(::reportException).getOrDefault(emptyList())
                .groupBy { it.sessionId }.mapValues { (_, songs) -> songs.count { it.mediaId in ids } }
        }
    }
    val current = saved.firstOrNull { it.session.id == active }
    val others = saved.filter { it.session.id != active }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = Edge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.sessions_title),
                style = LiquidTypography.title2,
                color = colors.label,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetButton(Icons.Rounded.Add, stringResource(R.string.sessions_new), enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                control.create()
            }
        }
        val limit = SessionsSheetState.limit
        Note(
            text = when {
                !enabled -> stringResource(R.string.sessions_together)
                limit > 0 && saved.size >= limit -> stringResource(R.string.sessions_limit, limit)
                else -> null
            },
            still = still,
        )
        Undo(
            count = closed?.sessions?.size ?: 0,
            still = still,
            onUndo = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                control.undoClose()
            },
        )
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            if (current != null) {
                item(key = "current") {
                    ActiveHeading(Modifier.settle(this, still))
                }
                item(key = current.session.id, contentType = "active") {
                    ActiveSession(
                        row = current,
                        available = available[current.session.id].takeIf { offline != null },
                        still = still,
                        modifier = Modifier.settle(this, still),
                        onClick = onDismiss,
                        onMore = { onMore(current.session.id) },
                    )
                }
            }
            if (others.isNotEmpty()) {
                item(key = "others") {
                    Heading(
                        stringResource(if (current != null) R.string.sessions_others else R.string.sessions_title),
                        Modifier.settle(this, still).padding(top = if (current != null) 14.dp else 0.dp),
                    )
                }
                items(others, key = { it.session.id }, contentType = { "session" }) { row ->
                    SavedSession(
                        row = row,
                        waiting = row.session.id == ready,
                        available = available[row.session.id].takeIf { offline != null },
                        enabled = enabled,
                        modifier = Modifier.settle(this, still),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            control.resume(row.session.id)
                        },
                        onMore = { onMore(row.session.id) },
                    )
                }
            }
            if (rows != null && rows.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.sessions_none),
                        style = LiquidTypography.subheadline,
                        color = colors.secondaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp),
                    )
                }
            }
        }
    }
}

private fun Modifier.settle(scope: LazyItemScope, still: Boolean): Modifier = if (still) this else with(scope) {
    this@settle.animateItem(
        fadeInSpec = tween(220),
        placementSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        fadeOutSpec = tween(180),
    )
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = LiquidTypography.footnote.copy(fontWeight = FontWeight.SemiBold),
        color = Liquid.colors.secondaryLabel,
        modifier = modifier.padding(start = Edge, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun ActiveHeading(modifier: Modifier) {
    val playing = LocalPlayerConnection.current?.isPlaying?.collectAsStateWithLifecycle()?.value == true
    Heading(stringResource(if (playing) R.string.sessions_now_playing else R.string.sessions_current), modifier)
}

@Composable
private fun ActiveSession(
    row: ListeningSessionRow,
    available: Int?,
    still: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val connection = LocalPlayerConnection.current ?: return
    val colors = Liquid.colors
    val song by connection.mediaMetadata.collectAsStateWithLifecycle()
    val playing by connection.isPlaying.collectAsStateWithLifecycle()
    val windows by connection.queueWindows.collectAsStateWithLifecycle()
    val index by connection.currentWindowIndex.collectAsStateWithLifecycle()
    val progress = remember { mutableFloatStateOf(-1f) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(connection, playing, song?.id, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            do {
                val length = connection.player.duration.takeIf { it > 0 } ?: ((song?.duration ?: 0) * 1000L)
                progress.floatValue = if (length > 0) (connection.player.currentPosition.toFloat() / length).coerceIn(0f, 1f) else -1f
                delay(500)
            } while (playing)
        }
    }
    val art = song?.thumbnailUrl ?: row.artwork
    val tone = art?.let(::cachedArtworkTones)?.takeIf { !it.isMonochrome }?.vivid ?: Color.Transparent
    val wash by animateColorAsState(tone.copy(alpha = if (tone == Color.Transparent) 0f else 0.10f), tween(if (still) 0 else 220), label = "sessionWash")
    val interaction = remember { MutableInteractionSource() }
    val total = windows.size
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .liquidPanel(PanelShape)
            .background(wash)
            .clickable(interaction, rememberRowHighlight(), role = Role.Button, onClick = onClick)
            .semantics { selected = true }
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(art, Modifier.size(ActiveArt), ArtShape, dissolve = true)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            val name = row.displayName(song?.title)
            NameLine(name, row.session.pinned)
            Text(
                listOfNotNull(song?.title?.takeIf { it != name }, song?.artists?.joinToString { it.name }?.ifBlank { null }).joinToString(" · "),
                style = LiquidTypography.footnote,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                NowPlayingBars(playing && !still, colors.accent, Modifier.size(11.dp))
                Text(
                    listOfNotNull(
                        if (index in 0 until total) stringResource(R.string.sessions_place, index + 1, total) else null,
                        stringResource(if (playing) R.string.sessions_playing else R.string.sessions_paused),
                    ).joinToString(" · "),
                    style = LiquidTypography.footnote.copy(fontFeatureSettings = "tnum"),
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 7.dp),
                )
            }
            if (available != null) OfflineLine(available, row.songs)
            ProgressLine({ progress.floatValue }, colors.accent, 3.dp, Modifier.padding(top = 9.dp))
        }
        MoreButton(onMore, tint = colors.secondaryLabel)
    }
}

@Composable
private fun SavedSession(
    row: ListeningSessionRow,
    waiting: Boolean,
    available: Int?,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val ground by animateColorAsState(if (waiting) colors.tertiaryFill else Color.Transparent, tween(200), label = "sessionWaiting")
    val fresh = stringResource(R.string.sessions_just_now)
    val waitingText = stringResource(R.string.sessions_ready)
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(PanelShape)
            .background(ground)
            .clickable(interaction, rememberRowHighlight(), enabled = enabled, role = Role.Button, onClickLabel = stringResource(R.string.sessions_resume), onClick = onClick)
            .semantics { if (waiting) stateDescription = waitingText }
            .padding(start = Edge, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.songs == 0) {
            Box(Modifier.size(RowArt).clip(ArtShape).background(colors.fill), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Layers, null, tint = colors.secondaryLabel, modifier = Modifier.size(24.dp))
            }
        } else {
            Artwork(row.artwork, Modifier.size(RowArt), ArtShape)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            NameLine(row.displayName(row.songTitle), row.session.pinned)
            if (row.songs == 0) {
                Small(if (waiting) waitingText else stringResource(R.string.sessions_empty))
            } else {
                val artists = remember(row.songArtists) { sessionArtists(row.songArtists).joinToString { it.name } }
                val named = row.session.name != null || row.session.title != null
                val line = listOfNotNull(row.songTitle.takeIf { named && row.displayName(null) != row.songTitle }, artists.ifBlank { null }).joinToString(" · ")
                if (line.isNotEmpty()) Small(line)
                Small(
                    listOf(
                        stringResource(R.string.sessions_place, ((row.playPosition ?: row.queuePosition ?: 0) + 1).coerceAtMost(row.songs), row.songs),
                        remember(row.session.lastAccessedAt, row.session.updatedAt) { sessionAge(maxOf(row.session.lastAccessedAt, row.session.updatedAt), fresh) },
                    ).joinToString(" · "),
                )
                if (available != null) OfflineLine(available, row.songs)
                val length = (row.songDuration ?: 0) * 1000f
                if (length > 0f && row.session.positionMs > 0) {
                    ProgressLine({ (row.session.positionMs / length).coerceIn(0f, 1f) }, colors.secondaryLabel, 2.dp, Modifier.padding(top = 7.dp, end = 4.dp))
                }
            }
        }
        MoreButton(onMore, tint = colors.secondaryLabel)
    }
}

@Composable
private fun SessionActions(
    control: ListeningSessions,
    row: ListeningSessionRow,
    isActive: Boolean,
    others: Boolean,
    enabled: Boolean,
    onBack: () -> Unit,
    onQueue: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val playing = LocalPlayerConnection.current?.isPlaying?.collectAsStateWithLifecycle()?.value == true
    var renaming by rememberSaveable { mutableStateOf(false) }
    val id = row.session.id
    val name = row.displayName(row.songTitle)
    val copyName = stringResource(R.string.sessions_copy_name, name)
    fun act(block: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        block()
        onBack()
    }

    if (renaming) {
        TextFieldDialog(
            title = { Text(stringResource(R.string.sessions_rename_title)) },
            initialTextFieldValue = TextFieldValue(name, TextRange(0, name.length)),
            isInputValid = { it.isNotBlank() },
            onDone = { control.rename(id, it) },
            onDismiss = { renaming = false },
        )
    }

    Column(Modifier.fillMaxWidth()) {
        PanelHeader(row, name, onBack)
        LazyColumn(contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item {
                Material3MenuGroup(
                    items = buildList {
                        if (!isActive || !playing) add(action(R.string.sessions_resume, Icons.Rounded.PlayArrow, enabled) { act { control.resume(id, play = true) } })
                        if (row.songs > 0) add(action(R.string.sessions_view_queue, Icons.AutoMirrored.Rounded.QueueMusic, onClick = onQueue))
                        add(action(R.string.sessions_rename, Icons.Rounded.Edit) { renaming = true })
                        add(
                            action(if (row.session.pinned) R.string.sessions_unpin else R.string.sessions_pin, Icons.Rounded.PushPin) {
                                act { control.pin(id, !row.session.pinned) }
                            },
                        )
                        if (row.songs > 0) {
                            add(action(R.string.sessions_duplicate, Icons.Rounded.ContentCopy) { act { control.duplicate(id, copyName) } })
                            add(
                                action(R.string.sessions_save_playlist, Icons.AutoMirrored.Rounded.PlaylistAdd) {
                                    val app = context.applicationContext
                                    scope.launch {
                                        withContext(NonCancellable) {
                                            val message = runCatching {
                                                val session = control.load(id) ?: return@runCatching R.string.sessions_gone
                                                saveSessionAsPlaylist(database, name, withContext(Dispatchers.Default) { session.queue().songs })
                                                R.string.sessions_saved_playlist
                                            }.onFailure(::reportException).getOrDefault(R.string.sessions_playlist_failed)
                                            Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                                        }
                                        onBack()
                                    }
                                },
                            )
                        }
                        add(
                            action(
                                R.string.sessions_close, Icons.Rounded.Close, enabled = !row.session.pinned && (enabled || !isActive),
                                note = R.string.sessions_close_pinned.takeIf { row.session.pinned }, destructive = true,
                            ) { act { control.close(id) } },
                        )
                        if (isActive && others) {
                            add(
                                action(R.string.sessions_close_others, Icons.Rounded.DeleteSweep, note = R.string.sessions_close_others_note) {
                                    act { control.closeOthers() }
                                },
                            )
                        }
                    },
                    descriptions = true,
                )
            }
        }
    }
}

private fun action(label: Int, icon: ImageVector, enabled: Boolean = true, note: Int? = null, destructive: Boolean = false, onClick: () -> Unit) =
    Material3MenuItemData(
        title = { Text(stringResource(label)) },
        description = note?.let { text -> { Text(stringResource(text)) } },
        icon = { Icon(icon, null, Modifier.size(20.dp)) },
        onClick = onClick.takeIf { enabled },
        destructive = destructive,
    )

@Composable
private fun SessionQueueView(control: ListeningSessions, row: ListeningSessionRow, onBack: () -> Unit) {
    val database = LocalDatabase.current
    val colors = Liquid.colors
    val songs by produceState<List<ListeningSessionQueueRow>?>(null, row.session.id) {
        runCatching {
            control.load(row.session.id)
            value = database.sessionDao.queue(row.session.id)
        }.onFailure(::reportException)
    }
    Column(Modifier.fillMaxWidth()) {
        PanelHeader(row, row.displayName(row.songTitle), onBack)
        val shown = songs ?: return@Column
        val start = remember(shown) { shown.indexOfFirst { it.entryId == row.session.currentEntryId }.coerceAtLeast(0) }
        LazyColumn(
            state = rememberLazyListState(start),
            contentPadding = PaddingValues(top = 10.dp, bottom = 20.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            items(shown, key = { it.entryId }) { entry ->
                val song = remember(entry) { entry.song.toMetadata() }
                val here = entry.entryId == row.session.currentEntryId
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = Edge, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(song.thumbnailUrl, Modifier.size(46.dp), RoundedCornerShape(8.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            song.title,
                            style = LiquidTypography.callout,
                            color = if (here) colors.accent else colors.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Small(song.artists.joinToString { it.name })
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(row: ListeningSessionRow, name: String, onBack: () -> Unit) {
    val colors = Liquid.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SheetButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), true, onBack)
        Artwork(row.artwork, Modifier.padding(start = 4.dp).size(46.dp), RoundedCornerShape(10.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = Edge)) {
            Text(name, style = LiquidTypography.headline, color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            Small(if (row.songs == 0) stringResource(R.string.sessions_empty) else pluralStringResource(R.plurals.liquid_songs_count, row.songs, row.songs))
        }
    }
}

@Composable
private fun SheetButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .pressScale(interaction, 0.9f)
            .clip(CircleShape)
            .clickable(interaction, rememberRowHighlight(), enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (enabled) Liquid.colors.label else Liquid.colors.tertiaryLabel, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun NameLine(name: String, pinned: Boolean) {
    val colors = Liquid.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            style = LiquidTypography.callout.copy(fontWeight = FontWeight.SemiBold),
            color = colors.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (pinned) {
            Icon(
                Icons.Rounded.PushPin,
                stringResource(R.string.sessions_pinned),
                tint = colors.secondaryLabel,
                modifier = Modifier.padding(start = 6.dp).size(14.dp),
            )
        }
    }
}

@Composable
private fun Small(text: String) {
    Text(
        text,
        style = LiquidTypography.footnote.copy(fontFeatureSettings = "tnum"),
        color = Liquid.colors.secondaryLabel,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 1.dp),
    )
}

@Composable
private fun OfflineLine(available: Int, songs: Int) {
    Small(stringResource(R.string.sessions_offline, available, songs))
}

@Composable
private fun ProgressLine(progress: () -> Float, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val track = Liquid.colors.fill
    Spacer(
        modifier.fillMaxWidth().height(height).drawBehind {
            if (progress() < 0f) return@drawBehind
            val round = CornerRadius(size.height / 2f)
            drawRoundRect(track, cornerRadius = round)
            drawRoundRect(color, size = Size(size.width * progress(), size.height), cornerRadius = round)
        },
    )
}

@Composable
private fun Note(text: String?, still: Boolean) {
    var last by remember { mutableStateOf("") }
    if (text != null && text != last) last = text
    Reveal(text != null, still) {
        Text(
            last,
            style = LiquidTypography.footnote,
            color = Liquid.colors.label,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Liquid.colors.tertiaryFill)
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun Undo(count: Int, still: Boolean, onUndo: () -> Unit) {
    val colors = Liquid.colors
    var last by remember { mutableStateOf(1) }
    if (count > 0 && count != last) last = count
    Reveal(count > 0, still) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.tertiaryFill)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pluralStringResource(R.plurals.sessions_closed, last, last),
                style = LiquidTypography.subheadline,
                color = colors.label,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = count > 0, role = Role.Button, onClick = onUndo).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.liquid_queue_undo), style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold), color = colors.accent)
            }
        }
    }
}

@Composable
private fun Reveal(visible: Boolean, still: Boolean, content: @Composable () -> Unit) {
    val ms = if (still) 0 else 200
    AnimatedVisibility(
        visible,
        enter = expandVertically(tween(ms, easing = FastOutSlowInEasing)) + fadeIn(tween(ms)),
        exit = shrinkVertically(tween(ms, easing = FastOutSlowInEasing)) + fadeOut(tween(ms * 3 / 4)),
    ) { content() }
}

@Composable
private fun ListeningSessionRow.displayName(song: String?): String =
    session.name ?: session.title ?: song ?: stringResource(R.string.sessions_new)

private fun sessionAge(at: Long, fresh: String): String {
    val now = System.currentTimeMillis()
    return if (now - at < DateUtils.MINUTE_IN_MILLIS) fresh
    else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}
