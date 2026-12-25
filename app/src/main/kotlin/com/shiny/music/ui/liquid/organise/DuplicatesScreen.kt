package com.shiny.music.ui.liquid.organise

import androidx.compose.ui.Modifier
import com.shiny.music.ui.liquid.listMotionAllowed
import com.shiny.music.ui.liquid.listRowMotion
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.organise.DuplicateCleaner
import com.shiny.music.organise.DuplicateGroup
import com.shiny.music.organise.Duplicates
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsRow
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

private class Removal(val song: LibrarySongRow, val keep: LibrarySongRow)

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cleaner: DuplicateCleaner,
) : ViewModel() {
    val groups = MutableStateFlow<List<DuplicateGroup>?>(null)
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)

    init {
        change {}
    }

    fun ignore(group: DuplicateGroup) = change { cleaner.ignore(group) }

    fun removeFromLibrary(song: LibrarySongRow, keep: LibrarySongRow) = change { cleaner.removeFromLibrary(song, keep) }

    fun fileDeleted(song: LibrarySongRow, keep: LibrarySongRow) = change {
        if (stillThere(song.id)) message.value = "The file wasn't deleted." else cleaner.fileDeleted(song, keep)
    }

    private fun stillThere(id: String): Boolean = runCatching {
        context.contentResolver.query(Uri.parse(id), arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() }
    }.getOrNull() != false

    private fun change(work: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            runCatching {
                work()
                groups.value = cleaner.find()
            }.onFailure {
                reportException(it)
                message.value = "That didn't work. Try again."
                if (groups.value == null) groups.value = emptyList()
            }
            busy.value = false
        }
    }
}

private fun describe(song: LibrarySongRow): String = buildList {
    add(if (song.local) "On this device" else if (song.downloaded) "Downloaded" else "Streaming")
    if (Duplicates.isLossless(song.mimeType)) add("Lossless")
    song.sizeBytes?.takeIf { song.local && it > 0 }?.let { add(String.format(Locale.US, "%.1f MB", it / 1_048_576f)) }
    song.album?.takeIf { it.isNotBlank() }?.let(::add)
    if (song.plays > 0) add(if (song.plays == 1) "1 play" else "${song.plays} plays")
}.joinToString(" · ")

@Composable
fun DuplicatesScreen(navController: NavController, viewModel: DuplicatesViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val groups by viewModel.groups.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    var asking by remember { mutableStateOf<Removal?>(null) }
    var deleting by remember { mutableStateOf<Removal?>(null) }
    val deleteFile = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val removal = deleting
        deleting = null
        if (removal != null && result.resultCode == Activity.RESULT_OK) viewModel.fileDeleted(removal.song, removal.keep)
    }
    val moving = listMotionAllowed()
    val canDeleteFiles = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.message.value = null
        }
    }
    asking?.let { removal ->
        val local = removal.song.local
        LiquidAlert(
            title = if (local) "Delete this file?" else "Remove from Library?",
            message = "“${removal.song.title}” hands its plays, like and playlist places to the copy that stays." +
                if (local) " The file is deleted from your device." else "",
            confirmLabel = if (local) "Delete" else "Remove",
            destructive = true,
            onConfirm = {
                if (!local) {
                    viewModel.removeFromLibrary(removal.song, removal.keep)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    deleting = removal
                    val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(Uri.parse(removal.song.id)))
                    deleteFile.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }
            },
            onDismiss = { asking = null },
        )
    }

    SettingsPage(title = "Duplicate songs", navController = navController) {
        val found = groups
        if (found == null) item(key = "looking") { SettingsNote("Looking…") }
        if (found != null && found.isEmpty()) item(key = "none") { SettingsNote("No duplicates found.") }
        items(found.orEmpty(), key = { it.key }) { group ->
            SettingsSection(title = group.songs.first().artist, modifier = if (moving) listRowMotion() else Modifier) {
                group.songs.forEachIndexed { index, song ->
                    val removable = if (song.local) canDeleteFiles else song.inLibrary || song.liked
                    SettingsRow(
                        title = song.title,
                        subtitle = describe(song),
                        trailing = if (removable) {
                            {
                                IconButton(enabled = !busy, onClick = { asking = Removal(song, group.songs.first { it.id != song.id }) }) {
                                    Icon(
                                        Icons.Rounded.RemoveCircle,
                                        contentDescription = "Remove copy ${index + 1} of ${song.title}",
                                        tint = Liquid.colors.destructive,
                                    )
                                }
                            }
                        } else null,
                    )
                }
                SettingsActionRow(title = "These aren't duplicates", enabled = !busy, onClick = { viewModel.ignore(group) }, divider = false)
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
