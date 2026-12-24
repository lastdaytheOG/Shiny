package com.shiny.music.ui.liquid.organise

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.constants.FillSongDetailsKey
import com.shiny.music.db.MusicDatabase
import com.shiny.music.organise.PlaylistBackup
import com.shiny.music.organise.PlaylistBackupFile
import com.shiny.music.organise.SmartPlaylists
import com.shiny.music.organise.SongDetailsFinder
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsGutter
import com.shiny.music.ui.liquid.settings.SettingsNavRow
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.ui.liquid.settings.SettingsToggleRow
import com.shiny.music.utils.rememberPreference
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

@Composable
internal fun OrganiseField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(if (number) text.filter(Char::isDigit).take(6) else text) },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsGutter, vertical = 6.dp),
    )
}

internal fun songs(count: Int) = if (count == 1) "1 song" else "$count songs"

@HiltViewModel
class OrganiseViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    database: MusicDatabase,
    private val backup: PlaylistBackup,
    private val finder: SongDetailsFinder,
    private val smartPlaylists: SmartPlaylists,
) : ViewModel() {
    val smartCount = database.organiseDao.smartPlaylists().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val folderCount = database.organiseDao.folders().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val filling = MutableStateFlow<String?>(null)

    fun export(uri: Uri) = work("The backup couldn't be saved.") {
        val file = backup.create()
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("The backup couldn't be saved.")
            stream.use { it.write(file.encode().toByteArray()) }
        }
        "Backed up ${file.playlists.size} playlists and ${songs(file.songs.size)}."
    }

    fun restore(uri: Uri) = work("The backup couldn't be restored.") {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytesUpTo(MAX_BACKUP_BYTES + 1)
                if (bytes.size > MAX_BACKUP_BYTES) throw IOException("This isn't a Shiny playlist backup.")
                bytes.decodeToString()
            }
        } ?: throw IOException("The backup couldn't be opened.")
        val result = backup.restore(PlaylistBackupFile.decode(text))
        smartPlaylists.refreshAll()
        buildString {
            append("Restored ${result.created} playlists")
            if (result.updated > 0) append(", updated ${result.updated}")
            append(". Added ${songs(result.songsAdded)}.")
            if (result.songsMissing > 0) append(" ${songs(result.songsMissing)} not found on this device.")
        }
    }

    fun fill() {
        if (filling.value != null) return
        filling.value = "Looking…"
        viewModelScope.launch {
            val run = runCatching { finder.fillMissing(200) { done, total -> filling.value = "$done of $total" } }.onFailure(::reportException).getOrNull()
            if (run != null && run.filled > 0) runCatching { smartPlaylists.refreshAll() }.onFailure(::reportException)
            filling.value = null
            message.value = when {
                run == null -> "Already running."
                run.offline && run.checked == 0 -> "The music catalogue couldn't be reached. Try again later."
                run.checked == 0 -> "Every song has already been checked."
                else -> "Checked ${songs(run.checked)}, found details for ${run.filled}" +
                    (if (run.covers > 0) " and ${run.covers} covers" else "") + "." +
                    if (run.more || run.offline) " Run it again for the rest." else ""
            }
        }
    }

    private fun work(failure: String, block: suspend () -> String) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            message.value = try {
                block()
            } catch (e: IOException) {
                e.message ?: failure
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                failure
            }
            busy.value = false
        }
    }

    private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
    }
}

@Composable
fun OrganiseScreen(navController: NavController, viewModel: OrganiseViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val smart by viewModel.smartCount.collectAsState()
    val folders by viewModel.folderCount.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val filling by viewModel.filling.collectAsState()
    val message by viewModel.message.collectAsState()
    var automatic by rememberPreference(FillSongDetailsKey, true)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(viewModel::export) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::restore) }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.message.value = null
        }
    }

    SettingsPage(title = "Organise", navController = navController) {
        item(key = "playlists") {
            SettingsSection(title = "Playlists") {
                SettingsNavRow(
                    title = "Smart playlists",
                    subtitle = "Fill themselves from rules you choose",
                    value = smart.takeIf { it > 0 }?.toString(),
                    onClick = { navController.navigate("settings/library/organise/smart") },
                )
                SettingsNavRow(
                    title = "Playlist folders",
                    value = folders.takeIf { it > 0 }?.toString(),
                    onClick = { navController.navigate("settings/library/organise/folders") },
                    divider = false,
                )
            }
        }
        item(key = "songs") {
            SettingsSection(title = "Songs") {
                SettingsNavRow(
                    title = "Browse by genre and decade",
                    onClick = { navController.navigate("settings/library/organise/browse") },
                )
                SettingsNavRow(
                    title = "Edit song tags",
                    subtitle = "Songs on this device",
                    onClick = { navController.navigate("settings/library/organise/tags") },
                )
                SettingsNavRow(
                    title = "Duplicate songs",
                    onClick = { navController.navigate("settings/library/organise/duplicates") },
                    divider = false,
                )
            }
        }
        item(key = "details") {
            SettingsSection(
                title = "Missing details",
                footer = "Finds genre, year, album and track number, and covers for device songs without one. Song titles and artists are sent to Apple's music catalogue to look them up.",
            ) {
                SettingsToggleRow(
                    title = "Fill in automatically",
                    subtitle = "While charging on Wi-Fi",
                    checked = automatic,
                    onCheckedChange = { automatic = it },
                )
                SettingsActionRow(
                    title = if (filling != null) "Finding details" else "Find details now",
                    subtitle = filling,
                    enabled = filling == null,
                    onClick = viewModel::fill,
                    divider = false,
                )
            }
        }
        item(key = "backup") {
            SettingsSection(
                title = "Playlist backup",
                footer = "Saves your playlists, folders and smart playlists to one file. Restoring adds what is missing and never removes a song. Music files aren't included.",
            ) {
                SettingsActionRow(
                    title = "Back up playlists",
                    enabled = !busy,
                    onClick = { save.launch("Shiny playlists ${LocalDate.now()}.json") },
                )
                SettingsActionRow(
                    title = "Restore playlists",
                    enabled = !busy,
                    onClick = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                    divider = false,
                )
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
