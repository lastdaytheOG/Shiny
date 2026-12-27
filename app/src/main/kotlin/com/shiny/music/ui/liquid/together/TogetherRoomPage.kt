package com.shiny.music.ui.liquid.together

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavController
import com.shiny.music.R
import com.shiny.music.models.MediaMetadata
import com.shiny.music.together.MODE_PHONE
import com.shiny.music.together.MODE_REMOTE
import com.shiny.music.together.TogetherMember
import com.shiny.music.together.TogetherPlayback
import com.shiny.music.together.TogetherQueueItem
import com.shiny.music.together.TogetherSession
import com.shiny.music.together.TogetherSyncPolicy
import com.shiny.music.together.toMediaMetadata
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidPullDownMenu
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.LocalLiquidBackdrop
import com.shiny.music.ui.liquid.LocalLiquidColors
import com.shiny.music.ui.liquid.LocalPageCovered
import com.shiny.music.ui.liquid.MenuAction
import com.shiny.music.ui.liquid.MenuDivider
import com.shiny.music.ui.liquid.MenuEntry
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.ScrollEdgeEffect
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.liquidDarkColors
import com.shiny.music.ui.liquid.listRowMotion
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.rememberLiquidBackdrop
import com.shiny.music.ui.liquid.statusBarHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

private val BarHeight = 56.dp
private val QuietTones = ArtworkTones(Color(0xFF26262A), Color(0xFF3A3A40))
private val Bright = Color.White
private val Soft = Color.White.copy(alpha = 0.64f)
private val Faint = Color.White.copy(alpha = 0.12f)

@Composable
internal fun TogetherRoomPage(
    session: TogetherSession,
    state: TogetherSession.State,
    navController: NavController,
    showBack: Boolean,
) {
    val room = state.room ?: return
    val menuState = LocalMenuState.current
    val tones = rememberArtworkTones(room.playback?.track?.thumbnail, QuietTones)
    val ground = lerp(tones.deep, Color.Black, 0.74f)
    val listState = rememberLazyListState()
    val backdrop = rememberLiquidBackdrop(ground)
    val topInset = statusBarHeight()
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
    }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmEnd by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val link = state.inviteUrl ?: session.inviteUrl(room.code)
    val invite = { menuState.show { InviteSheet(room.code, link) } }
    val people = { menuState.show { PeopleSheet(session, onInvite = invite) } }
    val queueRows = remember(room.queue) {
        val seen = HashMap<String, Int>()
        room.queue.map { item -> "q_${item.track.id}_${seen.merge(item.track.id, 1, Int::plus)}" to item }
    }
    val edge by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 } }

    CompositionLocalProvider(LocalLiquidColors provides liquidDarkColors(Liquid.colors.accent)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(ground)
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to lerp(tones.deep, tones.vivid, 0.16f),
                            0.62f to ground,
                            endY = size.height,
                        ),
                    )
                },
        ) {
            CompositionLocalProvider(LocalLiquidBackdrop provides null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
                    contentPadding = PaddingValues(top = topInset + BarHeight + 10.dp, bottom = liquidBottomPadding()),
                ) {
                    item(key = "stage") {
                        Box {
                            Stage(session, state, tones, ground, onInvite = invite, onPeople = people)
                            TogetherReactionsLayer(session = session, modifier = Modifier.matchParentSize())
                        }
                    }
                    if (state.isHost) {
                        items(room.requests, key = { "req_${it.id}" }) { request ->
                            RequestRow(
                                name = request.name,
                                onLetIn = { session.approve(request.id) },
                                onDecline = { session.deny(request.id) },
                                modifier = listRowMotion(),
                            )
                        }
                    }
                    item(key = "reactions") {
                        ReactionBar(
                            onReact = session::react,
                            modifier = Modifier.padding(horizontal = PageMargin - 6.dp).padding(top = 18.dp),
                        )
                    }
                    item(key = "queue_header") {
                        Column(Modifier.padding(horizontal = PageMargin).padding(top = 30.dp, bottom = 8.dp)) {
                            Text(stringResource(R.string.together_up_next), style = LiquidTypography.title2, color = Bright)
                            if (state.canAdd) {
                                SearchEntry(
                                    onClick = { menuState.show { TogetherAddSongs(session = session, onDismiss = menuState::dismiss) } },
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                        }
                    }
                    items(queueRows, key = { it.first }) { (_, item) ->
                        val voters = room.votes[item.track.id].orEmpty()
                        QueueRow(
                            item = item,
                            votes = voters.size,
                            voted = state.meId in voters,
                            entries = queueActions(session, state, item),
                            onVote = { session.vote(item.track.id, on = state.meId !in voters) },
                            modifier = listRowMotion(),
                        )
                    }
                }
            }

            ScrollEdgeEffect(
                backdrop = backdrop,
                background = ground,
                modifier = Modifier.fillMaxWidth().height(topInset + BarHeight + 16.dp),
                alpha = { if (edge) 1f else 0f },
            )

            CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(BarHeight)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(98.dp), contentAlignment = Alignment.CenterStart) {
                        if (showBack) LiquidBackButton(onClick = { navController.navigateUp() })
                    }
                    Text(
                        text = if (state.isHost) stringResource(R.string.together_session_yours)
                               else stringResource(R.string.together_session_of, state.host?.name.orEmpty()),
                        style = LiquidTypography.headline,
                        color = Bright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    )
                    Row(Modifier.width(98.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                        Box {
                            GlassIconButton(
                                icon = Icons.Rounded.ChatBubble,
                                onClick = { navController.navigate("together/chat") },
                                contentDescription = stringResource(R.string.together_messages),
                            )
                            if (state.unreadChat > 0) UnreadMark(state.unreadChat, Modifier.align(Alignment.TopEnd))
                        }
                        Box {
                            GlassIconButton(
                                icon = Icons.Rounded.MoreHoriz,
                                onClick = { menuOpen = true },
                                contentDescription = stringResource(R.string.more_options),
                            )
                            LiquidPullDownMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                entries = buildList {
                                    add(MenuAction(stringResource(R.string.together_invite), icon = Icons.Rounded.PersonAdd, onClick = invite))
                                    add(MenuAction(stringResource(R.string.together_people_title), icon = Icons.Rounded.Group, onClick = people))
                                    if (state.isHost) {
                                        add(MenuAction(stringResource(R.string.together_rules), icon = Icons.Rounded.Tune) {
                                            menuState.show { RulesSheet(session) }
                                        })
                                    } else {
                                        add(MenuDivider)
                                        add(MenuAction(stringResource(R.string.together_mode_phone), icon = Icons.Rounded.PhoneAndroid, checked = state.mode == MODE_PHONE) {
                                            session.setMode(MODE_PHONE)
                                        })
                                        add(MenuAction(stringResource(R.string.together_mode_remote), icon = Icons.Rounded.Speaker, checked = state.mode == MODE_REMOTE) {
                                            session.setMode(MODE_REMOTE)
                                        })
                                    }
                                    add(MenuDivider)
                                    add(MenuAction(stringResource(R.string.together_leave), icon = Icons.AutoMirrored.Rounded.Logout, destructive = true) {
                                        confirmLeave = true
                                    })
                                    if (state.isHost) {
                                        add(MenuAction(stringResource(R.string.together_end), icon = Icons.Rounded.PowerSettingsNew, destructive = true) {
                                            confirmEnd = true
                                        })
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmLeave) {
        LiquidAlert(
            title = stringResource(R.string.together_leave_title),
            message = if (state.isHost && state.listeners > 1) stringResource(R.string.together_leave_host_message) else null,
            confirmLabel = stringResource(R.string.together_leave),
            destructive = true,
            onConfirm = { session.leave() },
            onDismiss = { confirmLeave = false },
        )
    }
    if (confirmEnd) {
        LiquidAlert(
            title = stringResource(R.string.together_end_title),
            message = stringResource(R.string.together_end_message),
            confirmLabel = stringResource(R.string.together_end_confirm),
            destructive = true,
            onConfirm = { session.end() },
            onDismiss = { confirmEnd = false },
        )
    }
}

@Composable
private fun UnreadMark(count: Int, modifier: Modifier) {
    Box(
        modifier
            .offset(x = 3.dp, y = (-3).dp)
            .heightIn(min = 18.dp)
            .widthIn(min = 18.dp)
            .clip(CircleShape)
            .background(Liquid.colors.accent)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99" else count.toString(), style = LiquidTypography.caption2.copy(fontWeight = FontWeight.Bold), color = Liquid.colors.onAccent)
    }
}

@Composable
private fun Stage(
    session: TogetherSession,
    state: TogetherSession.State,
    tones: ArtworkTones,
    ground: Color,
    onInvite: () -> Unit,
    onPeople: () -> Unit,
) {
    val room = state.room ?: return
    val playback = room.playback
    val track = playback?.track
    val ring = lerp(lerp(tones.deep, tones.vivid, 0.16f), ground, 0.5f)
    Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(
            targetState = track?.thumbnail,
            transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(420)) },
            label = "togetherCover",
        ) { thumbnail ->
            Artwork(
                model = thumbnail,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .size(236.dp)
                    .shadow(20.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black),
            )
        }
        Faces(
            people = room.members.filter { it.connected }.sortedByDescending { it.id == room.hostId },
            ring = ring,
            onPeople = onPeople,
            onInvite = onInvite,
            modifier = Modifier.offset(y = (-22).dp),
        )
        Text(
            text = track?.title ?: stringResource(R.string.together_nothing_playing),
            style = LiquidTypography.title2,
            color = Bright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.offset(y = (-6).dp),
        )
        if (track != null) {
            val pick = state.pickedBy?.let {
                if (it == state.me?.name) stringResource(R.string.together_pick_yours) else stringResource(R.string.together_pick_of, it)
            }
            Text(
                text = listOfNotNull(track.artist.takeIf { it.isNotBlank() }, pick).joinToString(" · "),
                style = LiquidTypography.body,
                color = Soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.offset(y = (-4).dp),
            )
            Spacer(Modifier.height(12.dp))
            RoomProgress(session, playback, enabled = state.canControl)
        }
        Spacer(Modifier.height(8.dp))
        if (state.canControl) {
            val playing = playback?.playing == true
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                Key(Icons.Rounded.FastRewind, 38.dp, stringResource(R.string.together_previous)) { session.control("prev") }
                Key(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    56.dp,
                    stringResource(if (playing) R.string.together_pause else R.string.together_play),
                ) { session.control(if (playing) "pause" else "play") }
                Key(Icons.Rounded.FastForward, 38.dp, stringResource(R.string.together_next)) { session.control("next") }
            }
        } else if (track != null) {
            val here = room.skip.trackId == track.id
            val voted = here && state.meId in room.skip.voters
            val votes = if (here) room.skip.voters.size else 0
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(
                    text = if (votes > 0) stringResource(R.string.together_skip_votes, votes, room.skip.needed)
                           else stringResource(R.string.together_vote_skip),
                    selected = voted,
                    onClick = { session.voteSkip(!voted) },
                )
                if (state.following) {
                    Pill(
                        text = stringResource(if (state.locallyPaused) R.string.together_catch_up else R.string.together_pause_for_me),
                        selected = state.locallyPaused,
                        onClick = { if (state.locallyPaused) session.catchUp() else session.pauseForMe() },
                    )
                }
            }
        }
        statusText(state)?.let {
            Text(it, style = LiquidTypography.footnote, color = Soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun statusText(state: TogetherSession.State): String? {
    val drift = state.driftMs
    return when {
        state.reconnecting -> stringResource(R.string.together_reconnecting)
        !state.isGuest || state.room?.playback?.track == null -> null
        state.mode == MODE_REMOTE -> stringResource(R.string.together_on_host, state.host?.name.orEmpty())
        state.locallyPaused -> null
        state.room.playback.track.local -> stringResource(R.string.together_notice_local_song)
        !state.room.playback.playing -> null
        drift == null -> stringResource(R.string.together_sync_loading)
        abs(drift) <= 120 -> stringResource(R.string.together_sync_in, state.host?.name.orEmpty())
        else -> stringResource(R.string.together_sync_catching)
    }
}

@Composable
private fun Faces(
    people: List<TogetherMember>,
    ring: Color,
    onPeople: () -> Unit,
    onInvite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = 46.dp
    val step = 36.dp
    val shown = people.take(5)
    val more = people.size - shown.size
    val discs = shown.size + (if (more > 0) 1 else 0)
    val listening = stringResource(R.string.together_listening_count, people.size)
    val inviteLabel = stringResource(R.string.together_invite)
    Box(modifier.width(size + step * discs).height(size)) {
        Box(
            Modifier
                .width(step * discs + (size - step))
                .height(size)
                .clip(CircleShape)
                .combinedClickableNoRipple(onPeople)
                .semantics { contentDescription = listening },
        ) {
            shown.forEachIndexed { index, person ->
                Monogram(name = person.name, size = size, ring = ring, modifier = Modifier.offset(x = step * index))
            }
            if (more > 0) Disc(size, ring, Color(0xFF3A3A3F), Modifier.offset(x = step * shown.size)) {
                Text("+$more", style = LiquidTypography.footnote.copy(fontWeight = FontWeight.SemiBold), color = Bright)
            }
        }
        Disc(
            size,
            ring,
            Color.White,
            Modifier
                .offset(x = step * discs)
                .clip(CircleShape)
                .combinedClickableNoRipple(onInvite)
                .semantics { contentDescription = inviteLabel },
        ) { Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun Disc(size: Dp, ring: Color, fill: Color, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.size(size).background(ring, CircleShape).padding(2.dp).background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RoomProgress(session: TogetherSession, playback: TogetherPlayback, enabled: Boolean) {
    val position = remember { mutableLongStateOf(0L) }
    var held by remember { mutableFloatStateOf(-1f) }
    val covered by LocalPageCovered.current
    val duration = playback.track?.durationMs?.takeIf { it > 0 } ?: 1L
    LaunchedEffect(playback, covered) {
        while (isActive) {
            position.longValue = TogetherSyncPolicy.expectedPosition(playback, session.clock.serverNow()).coerceAtMost(duration)
            if (!playback.playing || playback.buffering || covered) break
            delay(250)
        }
    }
    val length by rememberUpdatedState(duration)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .then(
                    if (!enabled) Modifier else Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { session.control("seek", (it.x / size.width * length).toLong()) }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { held = (position.longValue.toFloat() / length).coerceIn(0f, 1f) },
                                onDragCancel = { held = -1f },
                                onDragEnd = {
                                    val target = (held * length).toLong()
                                    position.longValue = target
                                    held = -1f
                                    session.control("seek", target)
                                },
                            ) { change, by ->
                                change.consume()
                                held = (held + by / size.width).coerceIn(0f, 1f)
                            }
                        }
                )
                .drawBehind {
                    val fraction = if (held >= 0f) held else (position.longValue.toFloat() / duration).coerceIn(0f, 1f)
                    val thick = (if (held >= 0f) 8.dp else 5.dp).toPx()
                    val top = (size.height - thick) / 2f
                    val round = CornerRadius(thick / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.2f), Offset(0f, top), Size(size.width, thick), round)
                    drawRoundRect(Color.White.copy(alpha = 0.92f), Offset(0f, top), Size((size.width * fraction).coerceAtLeast(thick), thick), round)
                },
        )
        Row(Modifier.fillMaxWidth()) {
            TimeText({ if (held >= 0f) (held * duration).toLong() else position.longValue })
            Spacer(Modifier.weight(1f))
            Text(clock(duration), style = LiquidTypography.caption1, color = Soft)
        }
    }
}

@Composable
private fun TimeText(at: () -> Long) {
    val second by remember(at) { derivedStateOf { at() / 1000L } }
    Text(clock(second * 1000L), style = LiquidTypography.caption1, color = Soft)
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun Key(icon: ImageVector, size: Dp, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).combinedClickableNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Bright, modifier = Modifier.size(size)) }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(if (selected) Bright else Faint)
            .combinedClickableNoRipple(onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold), color = if (selected) Color.Black else Bright) }
}

@Composable
private fun SearchEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(CircleShape)
            .background(Faint)
            .combinedClickableNoRipple(onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Soft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.together_add_title), style = LiquidTypography.body, color = Soft)
    }
}

@Composable
private fun queueActions(session: TogetherSession, state: TogetherSession.State, item: TogetherQueueItem): List<MenuEntry> {
    val song: MediaMetadata = item.track.toMediaMetadata()
    val canRemove = state.isHost || (item.addedBy?.id != null && item.addedBy.id == state.meId)
    return buildList {
        if (state.canControl && state.canAdd && !item.track.local) {
            add(MenuAction(stringResource(R.string.together_add_now), icon = Icons.Rounded.PlayArrow) { session.playNow(song) })
        }
        if (state.canAdd && !item.track.local) {
            add(MenuAction(stringResource(R.string.together_add_next), icon = Icons.AutoMirrored.Rounded.PlaylistPlay) { session.add(listOf(song), next = true) })
        }
        if (canRemove) {
            add(MenuAction(stringResource(R.string.together_remove_song), icon = Icons.Rounded.Delete, destructive = true) { session.remove(item) })
        }
    }
}

@Composable
private fun QueueRow(
    item: TogetherQueueItem,
    votes: Int,
    voted: Boolean,
    entries: List<MenuEntry>,
    onVote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickableNoRipple { if (entries.isNotEmpty()) open = true }
                .heightIn(min = 66.dp)
                .padding(start = PageMargin, end = PageMargin - 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(model = item.track.thumbnail, shape = RoundedCornerShape(6.dp), modifier = Modifier.size(50.dp))
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(item.track.title, style = LiquidTypography.body, color = Bright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (item.pending) stringResource(R.string.together_adding) else item.track.artist,
                    style = LiquidTypography.subheadline,
                    color = Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item.addedBy?.let { Monogram(it.name, size = 24.dp, modifier = Modifier.padding(end = 6.dp)) }
            Vote(votes, voted, onVote)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = PageMargin)) {
            LiquidPullDownMenu(expanded = open, onDismiss = { open = false }, entries = entries)
        }
    }
}

@Composable
private fun Vote(votes: Int, voted: Boolean, onClick: () -> Unit) {
    val ink = if (voted) Liquid.colors.accent else Soft
    val label = stringResource(R.string.together_vote_up)
    Row(
        Modifier
            .height(44.dp)
            .widthIn(min = 44.dp)
            .clip(CircleShape)
            .combinedClickableNoRipple(onClick)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.ArrowUpward, null, tint = ink, modifier = Modifier.size(20.dp))
        if (votes > 0) {
            Spacer(Modifier.width(3.dp))
            Text(votes.toString(), style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold), color = ink)
        }
    }
}

@Composable
private fun RequestRow(name: String, onLetIn: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val decline = stringResource(R.string.together_decline)
    Row(
        modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(top = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Monogram(name, size = 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, style = LiquidTypography.headline, color = Bright, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.together_wants_to_join), style = LiquidTypography.subheadline, color = Soft)
        }
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .combinedClickableNoRipple(onDecline)
                .semantics { contentDescription = decline },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, null, tint = Soft, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(4.dp))
        LiquidButton(
            text = stringResource(R.string.together_let_in),
            tone = ButtonTone.Filled,
            containerColor = Bright,
            contentColor = Color.Black,
            height = 40.dp,
            onClick = onLetIn,
        )
    }
}
