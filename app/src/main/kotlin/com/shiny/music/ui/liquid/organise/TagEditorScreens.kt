package com.shiny.music.ui.liquid.organise

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.SharedHttp
import com.shiny.music.artwork.ArtworkMatcher
import com.shiny.music.db.MusicDatabase
import com.shiny.music.organise.SongDetailsFinder
import com.shiny.music.organise.TagEditor
import com.shiny.music.organise.TagForm
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.library.LibraryTrackRow
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class TagSongsViewModel @Inject constructor(database: MusicDatabase) : ViewModel() {
    val query = MutableStateFlow("")
    val songs = combine(database.localSongs(), query) { songs, query ->
        val words = query.trim()
        if (words.isEmpty()) songs else songs.filter { song ->
            song.song.title.contains(words, ignoreCase = true) || song.artists.any { it.name.contains(words, ignoreCase = true) } ||
                song.song.albumName?.contains(words, ignoreCase = true) == true
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val edited = database.organiseDao.editedIds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun TagSongsScreen(navController: NavController, viewModel: TagSongsViewModel = hiltViewModel()) {
    val query by viewModel.query.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val edited by viewModel.edited.collectAsState()
    val editedIds = remember(edited) { edited.toHashSet() }
    SettingsPage(title = "Edit song tags", navController = navController) {
        item(key = "search") { OrganiseField("Search songs", query, { viewModel.query.value = it }) }
        songs?.let { list ->
            if (list.isEmpty()) {
                item(key = "empty") { SettingsNote(if (query.isBlank()) "No songs on this device yet." else "No songs match.") }
            }
            items(list, key = { it.id }) { song ->
                val artist = song.artists.joinToString(", ") { it.name }
                LibraryTrackRow(
                    title = song.song.title,
                    subtitle = if (song.id in editedIds) "Edited · $artist" else artist,
                    artwork = song.thumbnailUrl,
                    onClick = { navController.navigate("settings/library/organise/tags/${Uri.encode(song.id)}") },
                )
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}

@HiltViewModel
class TagEditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val editor: TagEditor,
    private val finder: SongDetailsFinder,
    private val database: MusicDatabase,
    savedState: SavedStateHandle,
) : ViewModel() {
    val songId = savedState.get<String>("songId")!!
    val form = MutableStateFlow<TagForm?>(null)
    val cover = MutableStateFlow<ByteArray?>(null)
    val busy = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    val finished = MutableStateFlow(false)
    private var shown = TagForm()

    init {
        viewModelScope.launch {
            val loaded = runCatching { editor.load(songId) }.onFailure(::reportException).getOrNull()
            if (loaded == null) message.value = "This song's tags couldn't be read." else {
                shown = loaded
                form.value = loaded
            }
        }
    }

    fun pickCover(uri: Uri) = work(null) {
        cover.value = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
    }

    fun find() = work("Looking…") {
        val current = form.value ?: return@work
        val seconds = withContext(Dispatchers.IO) { database.getSongByIdBlocking(songId)?.song?.duration ?: 0 }
        val found = finder.lookUp(current.title, current.artist, current.album.ifBlank { null }, seconds)
        if (found == null) {
            message.value = "No match found. Check the title and artist."
            return@work
        }
        form.value = current.with(found)
        found.coverUrl?.let { ArtworkMatcher.sized(it, 1000) }?.let { url ->
            withContext(Dispatchers.IO) {
                SharedHttp.client.newCall(Request.Builder().url(url).build()).execute().use { if (it.isSuccessful) it.body.bytes() else null }
            }?.let { cover.value = it }
        }
        message.value = "Found. Check it, then save."
    }

    fun save() = work("Saving…") {
        editor.save(songId, form.value ?: return@work, shown, cover.value)
        finished.value = true
    }

    fun reset() = work("Restoring…") {
        editor.reset(songId)
        finished.value = true
    }

    private fun work(label: String?, block: suspend () -> Unit) {
        if (busy.value != null) return
        busy.value = label ?: ""
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IOException) {
                message.value = e.message ?: "That didn't work. Try again."
            } catch (e: Exception) {
                reportException(e)
                message.value = "That didn't work. Try again."
            } finally {
                busy.value = null
            }
        }
    }
}

@Composable
fun TagEditorScreen(navController: NavController, viewModel: TagEditorViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val form by viewModel.form.collectAsState()
    val cover by viewModel.cover.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val finished by viewModel.finished.collectAsState()
    var resetting by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(viewModel::pickCover) }

    LaunchedEffect(finished) { if (finished) navController.navigateUp() }
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.message.value = null
        }
    }
    if (resetting) {
        LiquidAlert(
            title = "Use the file's own tags?",
            message = "Your edits and cover for this song are removed.",
            confirmLabel = "Restore",
            destructive = true,
            onConfirm = viewModel::reset,
            onDismiss = { resetting = false },
        )
    }

    SettingsPage(title = "Edit tags", navController = navController) {
        form?.let { tags ->
            val idle = busy == null
            fun set(next: TagForm) {
                viewModel.form.value = next
            }
            item(key = "cover") {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = cover ?: "${viewModel.songId}/albumart",
                        contentDescription = "Cover",
                        modifier = Modifier.size(160.dp).clip(RoundedCornerShape(14.dp)),
                    )
                }
            }
            item(key = "find") {
                SettingsSection {
                    SettingsActionRow(title = "Choose a cover", enabled = idle, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                    SettingsActionRow(title = "Find details online", subtitle = busy?.takeIf { it.isNotEmpty() }, enabled = idle, onClick = viewModel::find, divider = false)
                }
            }
            item(key = "title") { OrganiseField("Title", tags.title, { set(tags.copy(title = it)) }, enabled = idle) }
            item(key = "artist") { OrganiseField("Artists, separated by commas", tags.artist, { set(tags.copy(artist = it)) }, enabled = idle) }
            item(key = "album") { OrganiseField("Album", tags.album, { set(tags.copy(album = it)) }, enabled = idle) }
            item(key = "albumArtist") { OrganiseField("Album artist", tags.albumArtist, { set(tags.copy(albumArtist = it)) }, enabled = idle) }
            item(key = "genre") { OrganiseField("Genre", tags.genre, { set(tags.copy(genre = it)) }, enabled = idle) }
            item(key = "year") { OrganiseField("Year", tags.year, { set(tags.copy(year = it)) }, number = true, enabled = idle) }
            item(key = "track") { OrganiseField("Track number", tags.track, { set(tags.copy(track = it)) }, number = true, enabled = idle) }
            item(key = "disc") { OrganiseField("Disc number", tags.disc, { set(tags.copy(disc = it)) }, number = true, enabled = idle) }
            item(key = "composer") { OrganiseField("Composer", tags.composer, { set(tags.copy(composer = it)) }, enabled = idle) }
            item(key = "save") {
                SettingsSection(footer = "Edits are kept in Shiny. The music file itself isn't changed, but a copy exported as MP3 carries them.") {
                    SettingsActionRow(title = "Save", enabled = idle && tags.title.isNotBlank(), onClick = viewModel::save)
                    SettingsActionRow(title = "Use the file's own tags", destructive = true, enabled = idle, onClick = { resetting = true }, divider = false)
                }
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
