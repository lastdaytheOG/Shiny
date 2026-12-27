package com.shiny.music.importer

import android.content.Context
import android.net.Uri
import com.shiny.music.spotifyimport.SpotifyImportRepository
import com.shiny.music.spotifyimport.isTransientNetworkFailure
import com.shiny.music.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.compose.runtime.Immutable
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class FoundList(val key: String, val name: String, val songs: Int)

@Immutable
data class FoundHistory(val key: String, val plays: Int, val minutes: Long, val years: String, val estimated: Boolean)

@Immutable
data class FoundImport(val title: String, val lists: List<FoundList>, val history: FoundHistory?, val note: String?)

@Immutable
data class ColumnQuestion(val names: List<String>, val title: Int, val artist: Int)

@Immutable
data class ImportUi(
    val reading: Boolean = false,
    val saving: Boolean = false,
    val found: List<FoundImport> = emptyList(),
    val chosen: Set<String> = emptySet(),
    val columns: ColumnQuestion? = null,
    val error: String? = null,
    val done: String? = null,
) {
    val busy: Boolean get() = reading || saving
}

@Singleton
class ImportSession @Inject constructor(
    @ApplicationContext private val context: Context,
    private val files: ImportFiles,
    private val links: LinkReader,
    private val store: ImportStore,
    private val spotify: SpotifyImportRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(ImportUi())
    val state: StateFlow<ImportUi> = _state.asStateFlow()
    private var job: Job? = null
    private var found: List<ReadImport> = emptyList()
    private var table: CsvTable? = null

    fun readFiles(uris: List<Uri>) = read { files.read(uris) }

    fun readLink(text: String) = read { listOf(fromLink(text)) }

    private suspend fun fromLink(text: String): ReadImport {
        val link = ImportLink.parse(text)
        if (link is ImportLink.Spotify && link.kind == "playlist" && spotify.hasSession()) {
            val whole = try {
                spotify.readPlaylist(link.id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                null
            }
            if (whole != null && whole.tracks.isNotEmpty()) return ReadImport(ImportSource.Spotify, playlists = listOf(whole))
        }
        return links.read(text)
    }

    private fun read(block: suspend () -> List<ReadImport>) {
        if (_state.value.busy) return
        job = scope.launch {
            _state.value = ImportUi(reading = true)
            found = emptyList()
            table = null
            try {
                show(block())
            } catch (error: CancellationException) {
                _state.value = ImportUi()
                throw error
            } catch (error: UnknownColumns) {
                table = error.table
                val guess = error.table.guess
                _state.value = ImportUi(columns = ColumnQuestion(error.table.columnNames, guess.title, guess.artist))
            } catch (error: ImportException) {
                _state.value = ImportUi(error = error.message)
            } catch (error: Throwable) {
                reportException(error)
                _state.value = ImportUi(
                    error = if (error.isTransientNetworkFailure()) "You're offline. Connect to the internet and try again." else "That couldn't be read. Try again in a little while.",
                )
            }
        }
    }

    private fun show(imports: List<ReadImport>) {
        found = imports
        val shown = imports.mapIndexed { at, import ->
            FoundImport(
                title = import.title,
                lists = import.playlists.mapIndexedNotNull { index, list ->
                    if (list.tracks.isEmpty()) null else FoundList(listKey(at, index), list.name, list.tracks.size)
                },
                history = import.history?.takeIf { it.size > 0 }?.let { heard ->
                    val first = heard.first?.year
                    val last = heard.last?.year
                    FoundHistory(
                        key = historyKey(at),
                        plays = heard.plays,
                        minutes = heard.listenedMs / 60_000,
                        years = if (first == last) "$first" else "$first–$last",
                        estimated = heard.estimated,
                    )
                },
                note = import.note,
            )
        }
        _state.value = ImportUi(
            found = shown,
            chosen = shown.flatMapTo(HashSet()) { import -> import.lists.map { it.key } + listOfNotNull(import.history?.key) },
        )
    }

    fun toggle(key: String) = _state.update { it.copy(chosen = if (key in it.chosen) it.chosen - key else it.chosen + key) }

    fun chooseColumns(title: Int, artist: Int) {
        val columns = CsvColumns(title, artist)
        val lists = table?.takeIf { columns.complete }?.read(columns)?.filter { it.tracks.isNotEmpty() }.orEmpty()
        if (lists.isEmpty()) {
            _state.value = ImportUi(error = FileReader.NOTHING)
        } else {
            val name = lists.first().name
            show(listOf(ReadImport(ImportSource.File, title = name, sourceKey = "file:$name", playlists = lists)))
        }
    }

    fun setColumns(title: Int, artist: Int) = _state.update { it.copy(columns = it.columns?.copy(title = title, artist = artist)) }

    fun start() {
        val now = _state.value
        if (now.busy || now.chosen.isEmpty()) return
        val picked = found
        job = scope.launch {
            _state.value = now.copy(saving = true, error = null)
            try {
                var lists = 0
                var there = 0
                var history = false
                picked.forEachIndexed { at, import ->
                    val playlists = import.playlists.filterIndexed { index, _ -> listKey(at, index) in now.chosen }
                    val withHistory = historyKey(at) in now.chosen
                    if (playlists.isEmpty() && !withHistory) return@forEachIndexed
                    val saved = store.save(import, playlists, withHistory, localId = { idFor(import, it) }, mirror = import.source == ImportSource.Spotify && import.note == null)
                    lists += saved.playlists
                    there += saved.alreadyThere
                    history = history || withHistory
                }
                found = emptyList()
                ImportWorker.start(context)
                _state.value = ImportUi(done = summary(lists, there, history))
            } catch (error: CancellationException) {
                _state.value = now
                throw error
            } catch (error: Throwable) {
                reportException(error)
                _state.value = now.copy(error = "The import couldn't be saved. Check that the phone has free space and try again.")
            }
        }
    }

    private fun idFor(import: ReadImport, playlist: ReadPlaylist): String = when {
        import.source == ImportSource.Spotify && playlist.id.startsWith("SPOTIFY_PLAYLIST_") -> playlist.id
        import.source == ImportSource.Spotify && playlist.id.startsWith("playlist:") -> "SPOTIFY_PLAYLIST_" + playlist.id.removePrefix("playlist:")
        import.sourceKey == AppBackupReader.SHINY_KEY && playlist.id != "liked" -> playlist.id
        else -> playlistIdFor(import.sourceKey, playlist.id)
    }

    private fun summary(lists: Int, there: Int, history: Boolean): String = buildList {
        if (lists > 0) add(if (lists == 1) "1 playlist is in your library." else "$lists playlists are in your library.")
        if (there > 0) add(if (there == 1) "1 was already there." else "$there were already there.")
        if (history) add("Your listening history is in your stats.")
    }.joinToString(" ")

    fun cancel() {
        if (_state.value.saving) return
        job?.cancel()
        found = emptyList()
        table = null
        _state.value = ImportUi()
    }

    fun dismissMessage() = _state.update { it.copy(error = null, done = null) }

    fun lookAgain(batchId: String) {
        scope.launch {
            store.lookAgain(batchId)
            ImportWorker.start(context)
        }
    }

    fun act(block: suspend ImportStore.() -> Unit) {
        scope.launch { runCatching { store.block() }.onFailure(::reportException) }
    }

    private fun listKey(at: Int, index: Int) = "$at:$index"

    private fun historyKey(at: Int) = "$at:history"
}
