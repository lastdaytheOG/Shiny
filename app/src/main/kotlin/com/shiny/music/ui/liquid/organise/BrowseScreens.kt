package com.shiny.music.ui.liquid.organise

import android.net.Uri
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.db.entities.Song
import com.shiny.music.organise.SmartPlaylists
import com.shiny.music.ui.liquid.library.LibraryTrackRow
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNavRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val BROWSE = "settings/library/organise/browse"

class LibraryGroups(val genres: List<Pair<String, Int>>, val decades: List<Pair<Int, Int>>, val withoutGenre: Int) {
    companion object {
        fun of(songs: List<LibrarySongRow>): LibraryGroups {
            val genres = songs.mapNotNull { it.genre?.trim()?.takeIf(String::isNotEmpty) }.groupBy { it.lowercase() }
                .map { (_, same) -> same.first() to same.size }.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            val decades = songs.mapNotNull { it.year?.takeIf { year -> year > 0 }?.let { year -> year / 10 * 10 } }.groupingBy { it }.eachCount()
                .toList().sortedByDescending { it.first }
            return LibraryGroups(genres, decades, songs.count { it.genre.isNullOrBlank() })
        }

        fun matches(song: LibrarySongRow, kind: String, value: String): Boolean = when (kind) {
            "genre" -> song.genre?.trim().equals(value, ignoreCase = true)
            else -> song.year != null && song.year!! / 10 * 10 == value.toIntOrNull()
        }
    }
}

@HiltViewModel
class BrowseViewModel @Inject constructor(private val smartPlaylists: SmartPlaylists) : ViewModel() {
    val groups = MutableStateFlow<LibraryGroups?>(null)

    init {
        viewModelScope.launch {
            groups.value = runCatching {
                val songs = smartPlaylists.songs()
                withContext(Dispatchers.Default) { LibraryGroups.of(songs) }
            }.onFailure(::reportException).getOrDefault(LibraryGroups(emptyList(), emptyList(), 0))
        }
    }
}

@Composable
fun BrowseScreen(navController: NavController, viewModel: BrowseViewModel = hiltViewModel()) {
    val groups by viewModel.groups.collectAsState()
    SettingsPage(title = "Browse", navController = navController) {
        groups?.let { found ->
            if (found.genres.isEmpty() && found.decades.isEmpty()) {
                item(key = "empty") { SettingsNote("Nothing to group yet. Use Find details now on the Organise page to fill in genres and years.") }
            }
            if (found.genres.isNotEmpty()) {
                item(key = "genres") {
                    SettingsSection(title = "Genre", footer = if (found.withoutGenre > 0) "${songs(found.withoutGenre)} without a genre." else null) {
                        found.genres.forEachIndexed { index, (name, count) ->
                            SettingsNavRow(
                                title = name,
                                value = count.toString(),
                                onClick = { navController.navigate("$BROWSE/genre/${Uri.encode(name)}") },
                                divider = index < found.genres.lastIndex,
                            )
                        }
                    }
                }
            }
            if (found.decades.isNotEmpty()) {
                item(key = "decades") {
                    SettingsSection(title = "Decade") {
                        found.decades.forEachIndexed { index, (decade, count) ->
                            SettingsNavRow(
                                title = "${decade}s",
                                value = count.toString(),
                                onClick = { navController.navigate("$BROWSE/decade/$decade") },
                                divider = index < found.decades.lastIndex,
                            )
                        }
                    }
                }
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}

@HiltViewModel
class BrowseGroupViewModel @Inject constructor(
    private val smartPlaylists: SmartPlaylists,
    private val database: MusicDatabase,
    savedState: SavedStateHandle,
) : ViewModel() {
    val kind = savedState.get<String>("kind")!!
    val value = savedState.get<String>("value")!!
    val songs = MutableStateFlow<List<Song>>(emptyList())

    init {
        viewModelScope.launch {
            runCatching {
                val ids = smartPlaylists.songs().filter { LibraryGroups.matches(it, kind, value) }.map { it.id }
                withContext(Dispatchers.IO) { ids.chunked(900).flatMap { database.getSongsByIds(it) } }.sortedBy { it.song.title.lowercase() }
            }.onSuccess { songs.value = it }.onFailure(::reportException)
        }
    }
}

@Composable
fun BrowseGroupScreen(navController: NavController, viewModel: BrowseGroupViewModel = hiltViewModel()) {
    val list by viewModel.songs.collectAsState()
    val actions = rememberLiquidActions(navController)
    val title = if (viewModel.kind == "genre") viewModel.value else "${viewModel.value}s"
    SettingsPage(title = title, navController = navController) {
        if (list.isNotEmpty()) {
            item(key = "actions") {
                SettingsSection {
                    SettingsActionRow(title = "Shuffle ${songs(list.size)}", onClick = { actions?.playSongs(title, list, shuffle = true) }, divider = viewModel.kind == "genre")
                    if (viewModel.kind == "genre") {
                        SettingsNavRow(
                            title = "Make a smart playlist",
                            onClick = {
                                val name = Uri.encode(title)
                                navController.navigate("settings/library/organise/smart/edit?name=$name&genre=$name")
                            },
                            divider = false,
                        )
                    }
                }
            }
        }
        itemsIndexed(list, key = { _, song -> song.id }) { index, song ->
            LibraryTrackRow(
                title = song.song.title,
                subtitle = song.artists.joinToString(", ") { it.name },
                artwork = song.thumbnailUrl,
                onClick = { actions?.playSongs(title, list, index) },
                onLongClick = { actions?.menu(song) },
            )
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
