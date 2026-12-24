package com.shiny.music.ui.liquid.organise

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.PlaylistFolder
import com.shiny.music.db.entities.PlaylistFolderItem
import com.shiny.music.ui.component.TextFieldDialog
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNavRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsRow
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import javax.inject.Inject

private const val FOLDERS = "settings/library/organise/folders"

@Composable
private fun NameDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    TextFieldDialog(
        title = { Text(title) },
        initialTextFieldValue = TextFieldValue(initial, TextRange(initial.length)),
        isInputValid = { it.isNotBlank() },
        onDone = { onDone(it.trim()) },
        onDismiss = onDismiss,
    )
}

@HiltViewModel
class PlaylistFoldersViewModel @Inject constructor(private val database: MusicDatabase) : ViewModel() {
    val folders = database.organiseDao.folders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String) = database.query { organiseDao.upsert(PlaylistFolder(UUID.randomUUID().toString(), name, System.currentTimeMillis())) }
}

@Composable
fun PlaylistFoldersScreen(navController: NavController, viewModel: PlaylistFoldersViewModel = hiltViewModel()) {
    val folders by viewModel.folders.collectAsState()
    var naming by remember { mutableStateOf(false) }
    if (naming) NameDialog("New folder", "", viewModel::create) { naming = false }
    SettingsPage(title = "Playlist folders", navController = navController) {
        if (folders.isNotEmpty()) {
            item(key = "folders") {
                SettingsSection {
                    folders.forEachIndexed { index, folder ->
                        SettingsNavRow(
                            title = folder.name,
                            value = if (folder.playlistCount == 1) "1 playlist" else "${folder.playlistCount} playlists",
                            onClick = { navController.navigate("$FOLDERS/${folder.id}") },
                            divider = index < folders.lastIndex,
                        )
                    }
                }
            }
        }
        item(key = "new") {
            SettingsSection { SettingsActionRow(title = "New folder", onClick = { naming = true }, divider = false) }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}

@HiltViewModel
class PlaylistFolderViewModel @Inject constructor(private val database: MusicDatabase, savedState: SavedStateHandle) : ViewModel() {
    private val folderId = savedState.get<String>("folderId")!!
    val folder = database.organiseDao.folder(folderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val playlists = combine(database.organiseDao.playlists(), database.organiseDao.folderItems()) { playlists, items ->
        val folderOf = items.associate { it.playlistId to it.folderId }
        playlists.filter { folderOf[it.id] == folderId } to playlists.filter { folderOf[it.id] == null }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(playlistId: String) = database.query { organiseDao.upsert(PlaylistFolderItem(playlistId, folderId)) }

    fun remove(playlistId: String) = database.query { organiseDao.removeFromFolder(playlistId) }

    fun rename(name: String) = database.query { this@PlaylistFolderViewModel.folder.value?.let { organiseDao.upsert(it.copy(name = name)) } }

    fun delete() = database.query { organiseDao.deleteFolder(folderId) }
}

@Composable
fun PlaylistFolderScreen(navController: NavController, viewModel: PlaylistFolderViewModel = hiltViewModel()) {
    val folder by viewModel.folder.collectAsState()
    val lists by viewModel.playlists.collectAsState()
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val name = folder?.name.orEmpty()
    if (naming) NameDialog("Rename folder", name, viewModel::rename) { naming = false }
    if (deleting) {
        LiquidAlert(
            title = "Delete “$name”?",
            message = "The playlists inside stay in your library.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.delete()
                navController.navigateUp()
            },
            onDismiss = { deleting = false },
        )
    }
    SettingsPage(title = name, navController = navController) {
        val inside = lists?.first.orEmpty()
        val outside = lists?.second.orEmpty()
        if (lists != null && inside.isEmpty()) item(key = "empty") { SettingsNote("No playlists in this folder yet.") }
        if (inside.isNotEmpty()) {
            item(key = "inside") {
                SettingsSection {
                    inside.forEachIndexed { index, playlist ->
                        SettingsRow(
                            title = playlist.playlist.name,
                            subtitle = songs(playlist.songCount),
                            divider = index < inside.lastIndex,
                            onClick = { navController.navigate("local_playlist/${playlist.id}") },
                            trailing = {
                                IconButton(onClick = { viewModel.remove(playlist.id) }) {
                                    Icon(Icons.Rounded.RemoveCircle, contentDescription = "Take ${playlist.playlist.name} out of the folder", tint = Liquid.colors.destructive)
                                }
                            },
                        )
                    }
                }
            }
        }
        if (outside.isNotEmpty()) {
            item(key = "outside") {
                SettingsSection(title = "Add a playlist", footer = "Playlists already in another folder aren't listed.") {
                    outside.forEachIndexed { index, playlist ->
                        SettingsRow(
                            title = playlist.playlist.name,
                            subtitle = songs(playlist.songCount),
                            divider = index < outside.lastIndex,
                            onClick = { viewModel.add(playlist.id) },
                        )
                    }
                }
            }
        }
        item(key = "manage") {
            SettingsSection {
                SettingsActionRow(title = "Rename folder", onClick = { naming = true })
                SettingsActionRow(title = "Delete folder", destructive = true, onClick = { deleting = true }, divider = false)
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
