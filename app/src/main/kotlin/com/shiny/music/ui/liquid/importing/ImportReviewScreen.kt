package com.shiny.music.ui.liquid.importing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.ImportBatchRow
import com.shiny.music.db.entities.ImportState
import com.shiny.music.db.entities.ImportTrack
import com.shiny.music.importer.ImportOption
import com.shiny.music.importer.ImportSession
import com.shiny.music.importer.ImportStore
import com.shiny.music.importer.SongFinder
import com.shiny.music.importer.YouTubeSongSearch
import com.shiny.music.importer.toOption
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.LiquidSearchField
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SongRow
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsNote
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsRow
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.ui.liquid.settings.SettingsValueRow
import com.shiny.music.ui.liquid.settings.settingsCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

private const val SHOWN = 60

data class PickSearch(val searching: Boolean = false, val results: List<ImportOption>? = null, val failed: Boolean = false)

data class BatchState(val row: ImportBatchRow?)

@HiltViewModel
class ImportReviewViewModel @Inject constructor(
    saved: SavedStateHandle,
    database: MusicDatabase,
    private val session: ImportSession,
    private val search: YouTubeSongSearch,
) : ViewModel() {
    val batchId: String = saved.get<String>("batchId").orEmpty()
    private val dao = database.importDao
    val batch = dao.batchRow(batchId).map(::BatchState).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val toCheck = tracks(ImportState.Check)
    val missing = tracks(ImportState.Missing)
    val matched = tracks(ImportState.Matched)
    val picking = MutableStateFlow(PickSearch())
    private var searchJob: Job? = null

    private fun tracks(state: ImportState) =
        dao.tracks(batchId, state.name, SHOWN).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun choose(track: ImportTrack, option: ImportOption) = session.act { choose(track.id, option) }

    fun chooseAll() = session.act { chooseAll(batchId) }

    fun leaveOut(track: ImportTrack) = session.act { leaveOut(track.id) }

    fun lookAgain() = session.lookAgain(batchId)

    fun remove() = session.act { remove(batchId) }

    fun search(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            picking.value = PickSearch(searching = true)
            picking.value = try {
                PickSearch(results = (search.songs(query).take(12) + search.videos(query).take(6)).distinctBy { it.id }.map { it.toOption() })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                PickSearch(failed = true)
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        picking.value = PickSearch()
    }
}

private fun day(at: Long): String =
    LocalDate.ofEpochDay(Math.floorDiv(at, 86_400_000L)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
fun ImportReviewScreen(navController: NavController, viewModel: ImportReviewViewModel = hiltViewModel()) {
    val state by viewModel.batch.collectAsState()
    val toCheck by viewModel.toCheck.collectAsState()
    val missing by viewModel.missing.collectAsState()
    val matched by viewModel.matched.collectAsState()
    var opened by remember { mutableStateOf<ImportTrack?>(null) }
    var removing by remember { mutableStateOf(false) }
    val batch = state?.row

    LaunchedEffect(state) { if (state != null && batch == null) navController.navigateUp() }

    SettingsPage(title = batch?.title.orEmpty(), navController = navController) {
        if (batch == null) return@SettingsPage
        item(key = "overview") { Overview(batch) }
        if (batch.toCheck > 0) {
            item(key = "check") {
                SettingsSection(
                    title = "Check these",
                    footer = "Shiny isn't sure about these, so they aren't in your ${if (batch.history) "recommendations" else "playlists"} yet. Tap a song to choose.",
                ) {
                    SettingsActionRow(title = "Use the closest match for all ${count(batch.toCheck.toLong())}", onClick = viewModel::chooseAll)
                    Tracks(toCheck, batch.toCheck) { opened = it }
                }
            }
        }
        if (batch.missing > 0) {
            item(key = "missing") {
                SettingsSection(title = "Not found", footer = "Tap a song to search for it yourself.") {
                    SettingsActionRow(title = "Look again", onClick = viewModel::lookAgain)
                    Tracks(missing, batch.missing) { opened = it }
                }
            }
        }
        if (matched.isNotEmpty()) {
            item(key = "matched") {
                SettingsSection(title = "Found", footer = "Wrong song? Tap it to choose another.") {
                    Tracks(matched, batch.matched) { opened = it }
                }
            }
        }
        item(key = "remove") {
            SettingsSection(
                footer = if (batch.history) "Takes these plays out of your stats and recommendations." else "Clears this list. The playlists stay in your library.",
            ) {
                SettingsActionRow(
                    title = if (batch.history) "Remove this history" else "Clear from imports",
                    destructive = true,
                    onClick = { removing = true },
                    divider = false,
                )
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }

    opened?.let { track ->
        PickSheet(
            track = track,
            search = viewModel.picking.collectAsState().value,
            onSearch = viewModel::search,
            onChoose = { option ->
                viewModel.choose(track, option)
                opened = null
                viewModel.clearSearch()
            },
            onLeaveOut = {
                viewModel.leaveOut(track)
                opened = null
                viewModel.clearSearch()
            },
            onDismiss = {
                opened = null
                viewModel.clearSearch()
            },
        )
    }
    if (removing && batch != null) {
        LiquidAlert(
            title = if (batch.history) "Remove this history?" else "Clear this import?",
            message = if (batch.history) {
                "${plays(batch.plays)} from ${batch.title} will leave your stats and recommendations. You can import the file again."
            } else {
                "The playlists stay. Songs that weren't found will no longer be listed here."
            },
            confirmLabel = if (batch.history) "Remove" else "Clear",
            destructive = true,
            onConfirm = {
                removing = false
                viewModel.remove()
            },
            onDismiss = { removing = false },
        )
    }
}

@Composable
private fun Overview(batch: ImportBatchRow) {
    val rows = buildList {
        if (batch.history) {
            add("Plays" to count(batch.plays.toLong()))
            add("Time listened" to (if (batch.estimated) "about " else "") + listened(batch.listenedMs))
            val first = batch.firstAt
            val last = batch.lastAt
            if (first != null && last != null) {
                add("From" to day(first))
                add("To" to day(last))
            }
            add("Songs in recommendations" to count(batch.matched.toLong()))
        } else {
            add("Songs" to count(batch.tracks.toLong()))
            add("Found" to count(batch.matched.toLong()))
        }
        if (batch.pending > 0) add("Still looking for" to count(batch.pending.toLong()))
        if (batch.toCheck > 0) add("To check" to count(batch.toCheck.toLong()))
        if (batch.missing > 0) add("Not found" to count(batch.missing.toLong()))
    }
    SettingsSection(footer = "Your stats count every play. Recommendations use the songs you played most.".takeIf { batch.history }) {
        rows.forEachIndexed { index, (title, value) -> SettingsValueRow(title = title, value = value, divider = index != rows.lastIndex) }
    }
}

@Composable
private fun Tracks(tracks: List<ImportTrack>, total: Int, onOpen: (ImportTrack) -> Unit) {
    val more = total - tracks.size
    tracks.forEachIndexed { index, track ->
        SettingsRow(
            title = track.title,
            subtitle = trackLine(track),
            divider = index != tracks.lastIndex || more > 0,
            onClick = { onOpen(track) },
        )
    }
    if (more > 0) SettingsNote("And ${count(more.toLong())} more")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(
    track: ImportTrack,
    search: PickSearch,
    onSearch: (String) -> Unit,
    onChoose: (ImportOption) -> Unit,
    onLeaveOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Liquid.colors
    val offered = remember(track.id) { ImportStore.decode(track.options) }
    var query by remember(track.id) { mutableStateOf(listOf(SongFinder.leadArtist(track.artist), track.title).filter { it.isNotBlank() }.joinToString(" ")) }
    val options = search.results ?: offered
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = settingsCard(),
        contentColor = colors.label,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            item(key = "wanted") {
                Column(Modifier.padding(horizontal = PageMargin).padding(bottom = 14.dp)) {
                    Text(track.title, style = LiquidTypography.title3, color = colors.label)
                    Text(trackLine(track), style = LiquidTypography.subheadline, color = colors.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
                }
            }
            item(key = "search") {
                LiquidSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search",
                    onSearch = onSearch,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = 8.dp),
                )
            }
            val message = when {
                search.searching -> "Searching…"
                search.failed -> "The search didn't work. Check your connection and try again."
                options.isEmpty() -> "No matches yet. Change the words above and search."
                else -> null
            }
            if (message != null) {
                item(key = "message") {
                    Text(
                        message,
                        style = LiquidTypography.subheadline,
                        color = colors.secondaryLabel,
                        modifier = Modifier.padding(horizontal = PageMargin, vertical = 16.dp),
                    )
                }
            } else {
                items(options, key = { it.id }) { option ->
                    SongRow(
                        title = option.title,
                        subtitle = optionLine(option),
                        artwork = option.cover,
                        explicit = option.explicit,
                        isActive = option.id == track.songId,
                        onClick = { onChoose(option) },
                    )
                }
            }
            if (track.state == ImportState.Check.name || track.state == ImportState.Missing.name) {
                item(key = "leave") {
                    SettingsActionRow(title = "Leave this song out", destructive = true, onClick = onLeaveOut, divider = false)
                }
            }
        }
    }
}
