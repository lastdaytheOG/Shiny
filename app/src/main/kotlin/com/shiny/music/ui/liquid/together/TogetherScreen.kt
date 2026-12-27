package com.shiny.music.ui.liquid.together

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.shiny.music.R
import com.shiny.music.together.TogetherPreview
import com.shiny.music.together.TogetherServer
import com.shiny.music.together.TogetherSession
import com.shiny.music.ui.component.LocalMenuState
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.rememberRowHighlight
import kotlinx.coroutines.delay

@Composable
fun TogetherScreen(navController: NavController, showBack: Boolean) {
    val session = LocalTogether.current ?: return
    val state by session.state.collectAsState()
    if (state.isLive) TogetherRoomPage(session, state, navController, showBack)
    else Lobby(session, state, navController, showBack)
}

@Composable
private fun Lobby(
    session: TogetherSession,
    state: TogetherSession.State,
    navController: NavController,
    showBack: Boolean,
) {
    val colors = Liquid.colors
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    var alertShownFor by rememberSaveable { mutableLongStateOf(0L) }

    if (state.ending == TogetherSession.Ending.Unreachable && state.endedAt > alertShownFor) {
        val host = remember { TogetherServer.base(context)?.substringAfter("://").orEmpty() }
        LiquidAlert(
            title = stringResource(R.string.together_unreachable_title),
            message = stringResource(R.string.together_unreachable_message, host),
            confirmLabel = stringResource(R.string.login_retry),
            dismissLabel = stringResource(android.R.string.ok),
            onConfirm = session::start,
            onDismiss = { alertShownFor = state.endedAt },
        )
    }

    LargeTitlePage(
        title = stringResource(R.string.listen_together),
        navigationButton = if (showBack) ({ LiquidBackButton(onClick = { navController.navigateUp() }) }) else null,
        scrollToTopSignal = if (showBack) null else navController,
        actions = {
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                onClick = { navController.navigate("settings/together") },
                contentDescription = stringResource(R.string.settings),
            )
        },
    ) {
        item(key = "disc") {
            Box(Modifier.fillParentMaxHeight(0.42f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(128.dp).clip(CircleShape).background(colors.tertiaryFill),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.active) ActivityIndicator(size = 40.dp)
                    else Icon(Icons.Rounded.Headphones, null, tint = colors.accent, modifier = Modifier.size(58.dp))
                }
            }
        }

        if (state.active) {
            item(key = "arriving") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = PageMargin),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when (state.phase) {
                            TogetherSession.Phase.Starting -> stringResource(R.string.together_starting)
                            TogetherSession.Phase.Waiting -> state.waitingFor?.let { stringResource(R.string.together_waiting_for, it) }
                                ?: stringResource(R.string.together_waiting)
                            else -> stringResource(R.string.together_joining, spacedCode(state.code.orEmpty()))
                        },
                        style = LiquidTypography.title3,
                        color = colors.label,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    LiquidButton(text = stringResource(android.R.string.cancel), onClick = session::cancelJoin)
                }
            }
            return@LargeTitlePage
        }

        item(key = "doors") {
            Column(Modifier.padding(horizontal = PageMargin), horizontalAlignment = Alignment.CenterHorizontally) {
                state.ending?.let { endingText(it) }?.let { text ->
                    Text(
                        text = text,
                        style = LiquidTypography.subheadline,
                        color = colors.secondaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    )
                }
                if (!session.serverConfigured) {
                    LiquidButton(
                        text = stringResource(R.string.together_set_up_server),
                        height = 52.dp,
                        onClick = { navController.navigate("settings/together") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    return@Column
                }
                LiquidButton(
                    text = stringResource(R.string.together_start),
                    tone = ButtonTone.Filled,
                    height = 52.dp,
                    onClick = session::start,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                LiquidButton(
                    text = stringResource(R.string.together_join),
                    height = 52.dp,
                    onClick = { menuState.show { JoinSheet(session, menuState::dismiss) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.JoinSheet(session: TogetherSession, onDismiss: () -> Unit) {
    val colors = Liquid.colors
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    var code by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<TogetherPreview?>(null) }
    var looking by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(250)
        runCatching { focus.requestFocus() }
    }
    LaunchedEffect(code) {
        preview = null
        notFound = false
        if (code.length != 6) return@LaunchedEffect
        looking = true
        val found = session.preview(code)
        looking = false
        preview = found
        notFound = found == null
    }

    Column(Modifier.padding(horizontal = PageMargin).padding(top = 6.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.together_join), style = LiquidTypography.title2, color = colors.label, modifier = Modifier.weight(1f))
            LiquidButton(
                text = stringResource(R.string.together_paste),
                icon = Icons.Rounded.ContentPaste,
                height = 36.dp,
                onClick = {
                    val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
                    TogetherSession.normalizeCode(clip)?.let { code = it }
                },
            )
        }
        CodeCells(
            code = code,
            onCode = { code = it },
            error = notFound,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Box(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(top = 16.dp), contentAlignment = Alignment.Center) {
            val found = preview
            when {
                looking -> ActivityIndicator(size = 24.dp)
                notFound -> Text(
                    stringResource(R.string.together_code_not_found),
                    style = LiquidTypography.subheadline,
                    color = colors.destructive,
                    textAlign = TextAlign.Center,
                )
                found != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(model = found.playing?.thumbnail, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(60.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(
                            text = found.host?.let { stringResource(R.string.together_session_of, it) } ?: stringResource(R.string.listen_together),
                            style = LiquidTypography.headline,
                            color = colors.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = found.playing?.let { "${it.title} · ${it.artist}" }
                                ?: stringResource(R.string.together_listening_count, found.listeners),
                            style = LiquidTypography.subheadline,
                            color = colors.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        LiquidButton(
            text = stringResource(R.string.together_join_now),
            tone = ButtonTone.Filled,
            height = 52.dp,
            enabled = preview != null,
            containerColor = if (preview != null) colors.accent else colors.tertiaryFill,
            contentColor = if (preview != null) colors.onAccent else colors.tertiaryLabel,
            onClick = {
                preview?.let {
                    onDismiss()
                    session.join(it.code)
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
    }
}

@Composable
private fun endingText(ending: TogetherSession.Ending): String? = when (ending) {
    TogetherSession.Ending.Left -> null
    TogetherSession.Ending.HostEnded -> stringResource(R.string.together_ended_host)
    TogetherSession.Ending.Removed -> stringResource(R.string.together_ended_removed)
    TogetherSession.Ending.Blocked -> stringResource(R.string.together_ended_blocked)
    TogetherSession.Ending.Declined -> stringResource(R.string.together_ended_declined)
    TogetherSession.Ending.Full -> stringResource(R.string.together_ended_full)
    TogetherSession.Ending.NoSession -> stringResource(R.string.together_code_not_found)
    TogetherSession.Ending.Unreachable -> stringResource(R.string.together_ended_unreachable)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.combinedClickableNoRipple(onClick: () -> Unit): Modifier =
    combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = rememberRowHighlight(),
        onClick = onClick,
    )
