package com.shiny.music.ui.liquid.player

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.utils.isLocalMediaId
import com.shiny.music.playback.lossless.*

@Composable
internal fun RecordingFinder(id: String) {
    val connection = LocalPlayerConnection.current ?: return
    val current by connection.mediaMetadata.collectAsState()
    val track = current?.takeIf { it.id == id && !it.isVideoSong && !it.id.isLocalMediaId() } ?: return
    val service = connection.service
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf((Recording.clean(track.title) + " " + track.artists.firstOrNull()?.name.orEmpty()).trim().take(140)) }
    var submitted by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(if (expanded) "Close source finder" else "Find another recording")
    }
    if (!expanded) return
    var pages by remember { mutableStateOf<List<CataloguePage>?>(null) }
    LaunchedEffect(attempt) {
        if (attempt > 0) {
            pages = null
            pages = service.browseMatches(id, submitted)
        }
    }
    var policy by remember { mutableStateOf(service.matchDesk.policy) }
    var choosing by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { choosing = true }) { Text("Upgrades · " + policy.label + " ▾") }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            UpgradePolicy.entries.forEach { option ->
                DropdownMenuItem(text = { Text(option.label) }, onClick = {
                    choosing = false
                    policy = option
                    service.changeUpgradePolicy(id, option)
                })
            }
        }
    }
    Text("Search enabled providers for this song. Only verified audio can replace playback.",
        style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(value = query, onValueChange = { query = it.replace('\n', ' ').take(140) },
        singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Title or artist") })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = query.isNotBlank(), onClick = {
            submitted = query.trim()
            pages = null
            attempt++
            message = ""
        }) { Text("Search") }
        TextButton(onClick = {
            service.changeMatch(id, null)
            message = "Automatic matching restored"
        }) { Text("Reset choices") }
    }
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    if (attempt > 0 && pages == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    if (pages?.isEmpty() == true) Text("No eligible providers. Check connection, data saver and source settings.")
    pages?.forEach { page ->
        key(page.key, attempt) {
            HorizontalDivider()
            Text(page.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (page.note.isNotEmpty()) Text(page.note)
            var limit by remember { mutableIntStateOf(4) }
            page.rows.take(limit).forEach { row ->
                val rec = row.recording
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(rec.title.ifBlank { "Unknown title" }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge)
                    Text(listOf(rec.artists.joinToString(", "), rec.album,
                        if (rec.seconds > 0) "%d:%02d".format(rec.seconds / 60, rec.seconds % 60) else "",
                        row.format.take(32)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(row.detail, style = MaterialTheme.typography.labelMedium)
                    if (row.selectable) {
                        val pick = MatchChoice(page.key, row.id, submitted, page.key != SAAVN_SOURCE && row.format.aacLabel())
                        Row {
                            TextButton(enabled = (page.key != SAAVN_SOURCE && !pick.aac) || policy != UpgradePolicy.LosslessOnly, onClick = {
                                service.changeMatch(id, pick)
                                message = "Saved " + page.name + " · " + rec.title + ". Checking audio."
                            }) { Text("Prefer this") }
                            TextButton(onClick = {
                                service.changeMatch(id, pick, true)
                                message = "Excluded " + rec.title + " on " + page.name
                            }) { Text("Exclude") }
                        }
                    }
                }
            }
            if (page.rows.size > limit) TextButton(onClick = { limit += 6 }) { Text("More results") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProviderFinder(query: String, onSubmit: (String) -> Unit) {
    val service = LocalPlayerConnection.current?.service ?: return
    if (!service.canBrowseSources()) return
    var open by remember(query) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
        Text("Search enabled music sources")
    }
    if (!open) return
    val pages by produceState<List<CataloguePage>?>(null, query) {
        value = service.browseMatches(null, query.trim().take(140))
    }
    ModalBottomSheet(onDismissRequest = { open = false }) {
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(query, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Select a result to find it in Shiny.", style = MaterialTheme.typography.bodyMedium)
            }
            if (pages == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (pages?.isEmpty() == true) item { Text("No sources available") }
            pages.orEmpty().forEach { page ->
                item {
                    Text(page.name, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    if (page.note.isNotBlank()) Text(page.note)
                }
                items(page.rows.size) { index ->
                    val rec = page.rows[index].recording
                    TextButton(onClick = {
                        open = false
                        onSubmit((rec.title + " " + rec.artist).trim())
                    }, enabled = rec.title.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(rec.title.replaceFirstChar { it.titlecase() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(rec.artist, rec.album).filter { it.isNotBlank() }.joinToString(" / "),
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
