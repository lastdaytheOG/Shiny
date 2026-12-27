package com.shiny.music.ui.liquid.together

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.models.MediaMetadata
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.together.TogetherSession
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidSearchField
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Composable
fun ColumnScope.TogetherAddSongs(session: TogetherSession, onDismiss: () -> Unit) {
    val colors = Liquid.colors
    val database = LocalDatabase.current
    val state by session.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<MediaMetadata>>(emptyList()) }
    val added = remember { mutableStateListOf<String>() }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(250)
        runCatching { focusRequester.requestFocus() }
    }

    val picks by remember(database) {
        database.quickPicks().map { songs ->
            songs.filter { TogetherSession.isShareable(it.id) }.distinctBy { it.id }.take(20).map { it.toMediaMetadata() }
        }
    }.collectAsState(initial = emptyList())
    val liked by remember(database) {
        database.likedSongsByCreateDateAsc().map { songs ->
            songs.filter { TogetherSession.isShareable(it.id) }.distinctBy { it.id }.takeLast(20).reversed().map { it.toMediaMetadata() }
        }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(query) {
        val text = query.trim()
        if (text.isEmpty()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        results = withContext(Dispatchers.IO) {
            YouTube.search(text, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                ?.items?.filterIsInstance<SongItem>()?.distinctBy { it.id }?.map { it.toMediaMetadata() }.orEmpty()
        }
        searching = false
    }

    fun add(song: MediaMetadata) {
        session.add(listOf(song), next = false)
        added += song.id
    }
    val play: ((MediaMetadata) -> Unit)? = if (!state.canControl) null else { song ->
        session.playNow(song)
        onDismiss()
    }

    LiquidSearchField(
        value = query,
        onValueChange = { query = it },
        placeholder = stringResource(R.string.together_add_search),
        focusRequester = focusRequester,
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(top = 6.dp, bottom = 6.dp),
    )

    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
        if (query.isBlank()) {
            if (picks.isNotEmpty()) {
                item(key = "picks_h") { Caption(stringResource(R.string.together_add_picks)) }
                items(picks, key = { "p_${it.id}" }) { song -> AddRow(song, song.id in added, play) { add(song) } }
            }
            if (liked.isNotEmpty()) {
                item(key = "liked_h") { Caption(stringResource(R.string.together_add_liked)) }
                items(liked, key = { "l_${it.id}" }) { song -> AddRow(song, song.id in added, play) { add(song) } }
            }
        } else {
            if (searching && results.isEmpty()) {
                item(key = "searching") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { ActivityIndicator() }
                }
            }
            items(results, key = { "r_${it.id}" }) { song -> AddRow(song, song.id in added, play) { add(song) } }
        }
        item(key = "tail") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        style = LiquidTypography.headline,
        color = Liquid.colors.label,
        modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun AddRow(song: MediaMetadata, added: Boolean, onPlay: ((MediaMetadata) -> Unit)?, onAdd: () -> Unit) {
    val colors = Liquid.colors
    val add = stringResource(R.string.together_add_songs)
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickableNoRipple { if (!added) onAdd() }
            .padding(start = PageMargin, end = PageMargin - 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(model = song.thumbnailUrl, shape = RoundedCornerShape(6.dp), modifier = Modifier.size(48.dp))
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(song.title, style = LiquidTypography.body, color = colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.artists.joinToString { it.name },
                style = LiquidTypography.subheadline,
                color = colors.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPlay != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).combinedClickableNoRipple { onPlay(song) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.together_add_now), tint = colors.label, modifier = Modifier.size(26.dp)) }
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).combinedClickableNoRipple { if (!added) onAdd() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                add,
                tint = if (added) colors.green else colors.accent,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
