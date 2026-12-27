package com.shiny.music.ui.liquid.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.R
import com.shiny.music.together.MODE_REMOTE
import com.shiny.music.together.TogetherMember
import com.shiny.music.together.TogetherSession
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidPullDownMenu
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.MenuAction
import com.shiny.music.ui.liquid.MenuDivider
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.settings.SettingsToggleRow

@Composable
internal fun ColumnScope.InviteSheet(code: String, link: String) {
    val colors = Liquid.colors
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (link.isNotEmpty()) InviteQrCode(text = link, modifier = Modifier.size(212.dp))
        Text(
            text = spacedCode(code),
            style = LiquidTypography.largeTitle,
            color = colors.label,
            letterSpacing = 3.sp,
            modifier = Modifier.padding(top = 20.dp, bottom = 22.dp),
        )
        LiquidButton(
            text = stringResource(R.string.together_send_invite),
            tone = ButtonTone.Filled,
            height = 52.dp,
            onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, context.getString(R.string.together_invite_message, spacedCode(code), link))
                }
                context.startActivity(Intent.createChooser(send, null))
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        LiquidButton(
            text = stringResource(R.string.together_copy_code),
            height = 52.dp,
            onClick = {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("Listen Together", code))
                Toast.makeText(context, R.string.together_code_copied, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ColumnScope.PeopleSheet(session: TogetherSession, onInvite: () -> Unit) {
    val state by session.state.collectAsState()
    val room = state.room ?: return
    val people = remember(room.members, room.hostId) {
        room.members.sortedWith(
            compareByDescending<TogetherMember> { it.id == room.hostId }.thenByDescending { it.connected }.thenBy { it.joinedAt },
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.together_people_title),
            style = LiquidTypography.title2,
            color = Liquid.colors.label,
            modifier = Modifier.weight(1f),
        )
        LiquidButton(text = stringResource(R.string.together_invite), height = 36.dp, onClick = onInvite)
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
        items(people, key = { it.id }) { person -> PersonRow(session, state, person) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun PersonRow(session: TogetherSession, state: TogetherSession.State, person: TogetherMember) {
    val colors = Liquid.colors
    val isMe = person.id == state.meId
    val isHost = person.id == state.room?.hostId
    var open by remember { mutableStateOf(false) }
    val role = when {
        !person.connected -> stringResource(R.string.together_person_away)
        isHost -> stringResource(R.string.together_person_host)
        person.mode == MODE_REMOTE -> stringResource(R.string.together_mode_remote)
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = PageMargin, end = PageMargin - 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Monogram(person.name, size = 44.dp, away = !person.connected)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                text = if (isMe) stringResource(R.string.together_you_named, person.name) else person.name,
                style = LiquidTypography.body,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (role != null) Text(role, style = LiquidTypography.subheadline, color = colors.secondaryLabel, maxLines = 1)
        }
        if (state.isHost && !isMe) {
            Box {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).combinedClickableNoRipple { open = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more_options), tint = colors.secondaryLabel, modifier = Modifier.size(22.dp)) }
                LiquidPullDownMenu(
                    expanded = open,
                    onDismiss = { open = false },
                    entries = buildList {
                        if (person.connected) {
                            add(MenuAction(stringResource(R.string.together_make_host), icon = Icons.Rounded.Star) { session.makeHost(person.id) })
                            add(MenuDivider)
                        }
                        add(MenuAction(stringResource(R.string.together_remove_person), icon = Icons.Rounded.PersonRemove, destructive = true) {
                            session.removeMember(person.id, block = false)
                        })
                        add(MenuAction(stringResource(R.string.together_block_person), icon = Icons.Rounded.Block, destructive = true) {
                            session.removeMember(person.id, block = true)
                        })
                    },
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.RulesSheet(session: TogetherSession) {
    val state by session.state.collectAsState()
    val rules = state.room?.settings ?: return
    Text(
        stringResource(R.string.together_rules),
        style = LiquidTypography.title2,
        color = Liquid.colors.label,
        modifier = Modifier.padding(horizontal = PageMargin).padding(top = 6.dp, bottom = 8.dp),
    )
    SettingsToggleRow(
        title = stringResource(R.string.together_rule_approval),
        checked = rules.approval == "ask",
        onCheckedChange = { session.updateSettings(approval = if (it) "ask" else "open") },
        divider = false,
    )
    SettingsToggleRow(
        title = stringResource(R.string.together_rule_add),
        checked = rules.guestsCanAdd,
        onCheckedChange = { session.updateSettings(guestsCanAdd = it) },
        divider = false,
    )
    SettingsToggleRow(
        title = stringResource(R.string.together_rule_control),
        checked = rules.guestsCanControl,
        onCheckedChange = { session.updateSettings(guestsCanControl = it) },
        divider = false,
    )
    SettingsToggleRow(
        title = stringResource(R.string.together_rule_votes),
        checked = rules.votesReorder,
        onCheckedChange = { session.updateSettings(votesReorder = it) },
        divider = false,
    )
    Spacer(Modifier.height(28.dp))
}
