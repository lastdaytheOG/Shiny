package com.shiny.music.ui.liquid.importing

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.ImportBatchRow
import com.shiny.music.importer.ColumnQuestion
import com.shiny.music.importer.FoundImport
import com.shiny.music.importer.ImportSession
import com.shiny.music.importer.ImportWorker
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.settings.LinkField
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsChoiceRow
import com.shiny.music.ui.liquid.settings.SettingsNavRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsRow
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ImportViewModel @Inject constructor(
    val session: ImportSession,
    database: MusicDatabase,
    @ApplicationContext context: Context,
) : ViewModel() {
    init {
        viewModelScope.launch(Dispatchers.IO) { if (database.importDao.pendingCount() > 0) ImportWorker.resume(context) }
    }

    val state = session.state
    val batches = database.importDao.batches().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

fun importReviewRoute(batchId: String) = "settings/import/review/${Uri.encode(batchId)}"

private fun titleOfColumn(name: String) = if (name.length > 28) name.take(27) + "…" else name

@Composable
fun ImportScreen(navController: NavController, viewModel: ImportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val batches by viewModel.batches.collectAsState()
    val session = viewModel.session
    var link by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) session.readFiles(uris)
    }
    val readLink = {
        if (link.isNotBlank()) session.readLink(link)
    }

    val fresh = state.done != null

    SettingsPage(title = "Import", navController = navController) {
        state.error?.let { message ->
            item(key = "error") {
                SettingsSection(title = "That didn't work") {
                    SettingsNote(message)
                    SettingsActionRow(title = "OK", onClick = session::dismissMessage, divider = false)
                }
            }
        }
        state.done?.let { message ->
            item(key = "done") {
                SettingsSection(title = "Imported", footer = "Songs appear as Shiny finds them. You can leave this page.") {
                    SettingsNote(message)
                    SettingsActionRow(title = "OK", onClick = session::dismissMessage, divider = false)
                }
            }
        }
        if (batches.isNotEmpty() && fresh) {
            item(key = "batches") { BatchSection(batches) { navController.navigate(importReviewRoute(it.id)) } }
        }
        state.columns?.let { question ->
            item(key = "columns") { ColumnSection(question, session::setColumns, session::chooseColumns, session::cancel) }
        }

        if (state.found.isNotEmpty()) {
            state.found.forEachIndexed { index, import ->
                item(key = "found$index") { FoundSection(import, state.chosen, enabled = !state.saving, onToggle = session::toggle) }
            }
            item(key = "start") {
                SettingsSection {
                    SettingsActionRow(
                        title = if (state.saving) "Importing…" else "Import",
                        enabled = !state.saving && state.chosen.isNotEmpty(),
                        onClick = {
                            link = ""
                            session.start()
                        },
                    )
                    SettingsActionRow(title = "Cancel", enabled = !state.saving, onClick = session::cancel, divider = false)
                }
            }
        } else if (state.columns == null) {
            item(key = "link") {
                SettingsSection(title = "From a link", footer = "A public playlist or album on Spotify, Apple Music, Deezer or YouTube Music.") {
                    LinkField(value = link, onValueChange = { link = it }, onDone = readLink, placeholder = "Paste a playlist link")
                    SettingsActionRow(
                        title = if (state.reading) "Reading…" else "Open link",
                        enabled = link.isNotBlank() && !state.busy,
                        onClick = readLink,
                        divider = false,
                    )
                }
            }
            item(key = "file") {
                SettingsSection(
                    title = "From a file",
                    footer = "A backup from another music app, a BitChord backup, a Spotify or Google Takeout export, or a CSV or M3U playlist.",
                ) {
                    SettingsActionRow(
                        title = if (state.reading) "Reading…" else "Choose files",
                        enabled = !state.busy,
                        onClick = { pick.launch(arrayOf("*/*")) },
                    )
                    SettingsNavRow(
                        title = "How to get your files",
                        onClick = { navController.navigate("settings/import/help") },
                        divider = false,
                    )
                }
            }
            item(key = "account") {
                SettingsSection(title = "From an account") {
                    SettingsNavRow(
                        title = "Spotify",
                        subtitle = "All your playlists and liked songs",
                        onClick = { navController.navigate("settings/spotify_import") },
                        divider = false,
                    )
                }
            }
        }

        if (batches.isNotEmpty() && !fresh) {
            item(key = "batches") { BatchSection(batches) { navController.navigate(importReviewRoute(it.id)) } }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}

@Composable
private fun FoundSection(import: FoundImport, chosen: Set<String>, enabled: Boolean, onToggle: (String) -> Unit) {
    val check: @Composable () -> Unit = {
        Icon(Icons.Rounded.Check, "Selected", tint = Liquid.colors.accent, modifier = Modifier.size(20.dp))
    }
    val history = import.history
    SettingsSection(
        title = "Found in ${import.title}",
        footer = import.note ?: "Shiny can't know how long you listened to each YouTube song, so the time is an estimate.".takeIf { history?.estimated == true },
    ) {
        if (history != null) {
            SettingsRow(
                title = "Listening history",
                subtitle = historyLine(history),
                trailing = if (history.key in chosen) check else null,
                enabled = enabled,
                divider = import.lists.isNotEmpty(),
                onClick = { onToggle(history.key) },
            )
        }
        import.lists.forEachIndexed { index, list ->
            SettingsRow(
                title = list.name,
                subtitle = songs(list.songs),
                trailing = if (list.key in chosen) check else null,
                enabled = enabled,
                divider = index != import.lists.lastIndex,
                onClick = { onToggle(list.key) },
            )
        }
    }
}

@Composable
private fun ColumnSection(question: ColumnQuestion, onSet: (Int, Int) -> Unit, onChoose: (Int, Int) -> Unit, onCancel: () -> Unit) {
    val columns = question.names.indices.toList()
    SettingsSection(title = "Which column is which?") {
        SettingsChoiceRow(
            title = "Song",
            options = columns,
            selected = question.title,
            label = { titleOfColumn(question.names[it]) },
            onSelect = { onSet(it, question.artist) },
        )
        SettingsChoiceRow(
            title = "Artist",
            options = columns,
            selected = question.artist,
            label = { question.names.getOrNull(it)?.let(::titleOfColumn) ?: "Choose" },
            onSelect = { onSet(question.title, it) },
        )
        SettingsActionRow(
            title = "Continue",
            enabled = question.title >= 0 && question.artist >= 0 && question.title != question.artist,
            onClick = { onChoose(question.title, question.artist) },
        )
        SettingsActionRow(title = "Cancel", onClick = onCancel, divider = false)
    }
}

@Composable
private fun BatchSection(batches: List<ImportBatchRow>, onOpen: (ImportBatchRow) -> Unit) {
    SettingsSection(title = "Your imports") {
        batches.forEachIndexed { index, batch ->
            SettingsNavRow(
                title = batch.title,
                subtitle = batchLine(batch),
                onClick = { onOpen(batch) },
                divider = index != batches.lastIndex,
            )
        }
    }
}

@Composable
fun ImportHelpScreen(navController: NavController) {
    SettingsPage(title = "Get your files", navController = navController) {
        item(key = "spotify") {
            SettingsSection(title = "Spotify listening history") {
                SettingsNote("On spotify.com, open Account, then Account privacy. Ask for your extended streaming history. Spotify emails a ZIP file, usually within 30 days. Choose that ZIP here without unpacking it.")
            }
        }
        item(key = "youtube") {
            SettingsSection(title = "YouTube Music listening history") {
                SettingsNote("On takeout.google.com, select only YouTube and YouTube Music. Under Multiple formats, change History from HTML to JSON. Choose the finished ZIP here.")
            }
        }
        item(key = "bitchord") {
            SettingsSection(title = "BitChord") {
                SettingsNote("Make a backup in BitChord's settings and choose the file here. It holds your listening history, but not your playlists.")
            }
        }
        item(key = "backup") {
            SettingsSection(title = "Another music app") {
                SettingsNote("Many YouTube Music players make backups Shiny can read. Create one in that app and choose it here. Playlists, liked songs and listening history come over. Your Shiny settings and library stay as they are.")
            }
        }
        item(key = "lists") {
            SettingsSection(title = "CSV and M3U") {
                SettingsNote("Playlist files from Exportify, TuneMyMusic, Soundiiz and most desktop players work as they are.")
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
