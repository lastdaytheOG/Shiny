package com.shiny.music.ui.liquid.organise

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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.LibrarySongRow
import com.shiny.music.organise.SmartField
import com.shiny.music.organise.SmartOrder
import com.shiny.music.organise.SmartPlaylists
import com.shiny.music.organise.SmartRule
import com.shiny.music.organise.SmartRules
import com.shiny.music.organise.SmartTest
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidAlert
import com.shiny.music.ui.liquid.settings.SettingsActionRow
import com.shiny.music.ui.liquid.settings.SettingsChoiceRow
import com.shiny.music.ui.liquid.settings.SettingsNavRow
import com.shiny.music.ui.liquid.settings.SettingsPage
import com.shiny.music.ui.liquid.settings.SettingsRow
import com.shiny.music.ui.liquid.settings.SettingsSection
import com.shiny.music.ui.liquid.settings.SettingsTailSpace
import com.shiny.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val EDIT = "settings/library/organise/smart/edit"

private class Starter(val name: String, val rules: SmartRules)

private val Starters = listOf(
    Starter("Most played", SmartRules(listOf(SmartRule(SmartField.Plays, SmartTest.AtLeast, "3")), order = SmartOrder.MostPlayed, limit = 100)),
    Starter("Added this month", SmartRules(listOf(SmartRule(SmartField.Added, SmartTest.InLastDays, "30")))),
    Starter("Never played", SmartRules(listOf(SmartRule(SmartField.Plays, SmartTest.AtMost, "0")))),
    Starter(
        "Forgotten favourites",
        SmartRules(
            listOf(SmartRule(SmartField.Plays, SmartTest.AtLeast, "5"), SmartRule(SmartField.LastPlayed, SmartTest.NotInLastDays, "90")),
            order = SmartOrder.MostPlayed,
        ),
    ),
)

@HiltViewModel
class SmartPlaylistsViewModel @Inject constructor(database: MusicDatabase, private val smartPlaylists: SmartPlaylists) : ViewModel() {
    val playlists = database.organiseDao.smartPlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { runCatching { smartPlaylists.refreshAll() }.onFailure(::reportException) }
    }

    fun add(name: String, rules: SmartRules) {
        viewModelScope.launch { runCatching { smartPlaylists.save(null, name, rules) }.onFailure(::reportException) }
    }
}

@Composable
fun SmartPlaylistsScreen(navController: NavController, viewModel: SmartPlaylistsViewModel = hiltViewModel()) {
    val playlists by viewModel.playlists.collectAsState()
    val existing = playlists.orEmpty()
    SettingsPage(title = "Smart playlists", navController = navController) {
        if (existing.isNotEmpty()) {
            item(key = "yours") {
                SettingsSection(title = "Yours", footer = "They are in your Library with your other playlists, and update when you open them.") {
                    existing.forEachIndexed { index, playlist ->
                        SettingsNavRow(
                            title = playlist.name,
                            value = songs(playlist.songCount),
                            onClick = { navController.navigate("$EDIT?id=${playlist.playlistId}") },
                            divider = index < existing.lastIndex,
                        )
                    }
                }
            }
        }
        item(key = "new") {
            SettingsSection {
                SettingsActionRow(title = "New smart playlist", onClick = { navController.navigate(EDIT) }, divider = false)
            }
        }
        val ideas = Starters.filter { idea -> existing.none { it.name == idea.name } }
        if (playlists != null && ideas.isNotEmpty()) {
            item(key = "ideas") {
                SettingsSection(title = "Ready made") {
                    ideas.forEachIndexed { index, idea ->
                        SettingsActionRow(title = idea.name, onClick = { viewModel.add(idea.name, idea.rules) }, divider = index < ideas.lastIndex)
                    }
                }
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}

@HiltViewModel
class SmartPlaylistEditViewModel @Inject constructor(
    private val database: MusicDatabase,
    private val smartPlaylists: SmartPlaylists,
    savedState: SavedStateHandle,
) : ViewModel() {
    val id: String? = savedState.get<String>("id")?.takeIf { it.isNotBlank() }
    val name = MutableStateFlow(savedState.get<String>("name").orEmpty())
    val rules = MutableStateFlow(
        savedState.get<String>("genre")?.takeIf { it.isNotBlank() }?.let { SmartRules(listOf(SmartRule(SmartField.Genre, SmartTest.Is, it))) }
            ?: SmartRules(listOf(SmartRule(SmartField.Artist, SmartTest.Contains))),
    )
    val loaded = MutableStateFlow(id == null)
    val finished = MutableStateFlow(false)
    private val library = MutableStateFlow<List<LibrarySongRow>?>(null)
    val matching = combine(library, rules) { songs, rules -> songs?.let { rules.evaluate(it, SmartPlaylists.now(), id.hashCode()).size } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { library.value = runCatching { smartPlaylists.songs() }.onFailure(::reportException).getOrDefault(emptyList()) }
        if (id != null) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    database.getPlaylistByIdBlocking(id)?.let { name.value = it.playlist.name }
                    database.organiseDao.smartPlaylist(id)?.let { stored -> SmartRules.decode(stored.rules)?.let { rules.value = it } }
                }
                loaded.value = true
            }
        }
    }

    fun setRule(index: Int, rule: SmartRule) {
        rules.value = rules.value.copy(rules = rules.value.rules.mapIndexed { i, old -> if (i == index) rule else old })
    }

    fun addRule() {
        rules.value = rules.value.copy(rules = rules.value.rules + SmartRule(SmartField.Artist, SmartTest.Contains))
    }

    fun removeRule(index: Int) {
        rules.value = rules.value.copy(rules = rules.value.rules.filterIndexed { i, _ -> i != index })
    }

    fun save() = finish {
        val kept = rules.value.copy(rules = rules.value.rules.filter { it.complete })
        smartPlaylists.save(id, name.value.trim(), kept)
    }

    fun delete() = finish { id?.let { smartPlaylists.delete(it) } }

    private fun finish(work: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { work() }.onSuccess { finished.value = true }.onFailure(::reportException)
        }
    }
}

@Composable
fun SmartPlaylistEditScreen(navController: NavController, viewModel: SmartPlaylistEditViewModel = hiltViewModel()) {
    val name by viewModel.name.collectAsState()
    val rules by viewModel.rules.collectAsState()
    val loaded by viewModel.loaded.collectAsState()
    val matching by viewModel.matching.collectAsState()
    val finished by viewModel.finished.collectAsState()
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(finished) { if (finished) navController.navigateUp() }
    if (deleting) {
        LiquidAlert(
            title = "Delete “$name”?",
            message = "The songs stay in your library.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = viewModel::delete,
            onDismiss = { deleting = false },
        )
    }

    SettingsPage(title = if (viewModel.id == null) "New smart playlist" else "Smart playlist", navController = navController) {
        if (loaded) {
            item(key = "name") { OrganiseField("Name", name, { viewModel.name.value = it }) }
            rules.rules.forEachIndexed { index, rule ->
                item(key = "rule_$index") {
                    SettingsSection(title = "Rule ${index + 1}") {
                        SettingsChoiceRow(
                            title = "Look at",
                            options = SmartField.entries,
                            selected = rule.field,
                            label = { it.label },
                            onSelect = { field ->
                                viewModel.setRule(index, if (field.kind == rule.field.kind) rule.copy(field = field) else SmartRule(field, SmartTest.of(field.kind).first()))
                            },
                        )
                        SettingsChoiceRow(
                            title = "Condition",
                            options = SmartTest.of(rule.field.kind),
                            selected = rule.test,
                            label = { it.label },
                            onSelect = { viewModel.setRule(index, rule.copy(test = it)) },
                        )
                        if (rule.field.kind != SmartField.Kind.Flag) {
                            OrganiseField(
                                label = if (rule.field.kind == SmartField.Kind.Days) "Days" else rule.field.label,
                                value = rule.value,
                                onValueChange = { viewModel.setRule(index, rule.copy(value = it)) },
                                number = rule.field.kind != SmartField.Kind.Text,
                            )
                        }
                        SettingsRow(
                            title = "Remove rule",
                            divider = false,
                            trailing = {
                                IconButton(onClick = { viewModel.removeRule(index) }) {
                                    Icon(Icons.Rounded.RemoveCircle, contentDescription = "Remove rule ${index + 1}", tint = Liquid.colors.destructive)
                                }
                            },
                        )
                    }
                }
            }
            item(key = "options") {
                SettingsSection {
                    SettingsActionRow(title = "Add a rule", onClick = viewModel::addRule)
                    if (rules.rules.size > 1) {
                        SettingsChoiceRow(
                            title = "Songs must match",
                            options = listOf(true, false),
                            selected = rules.matchAll,
                            label = { if (it) "Every rule" else "Any rule" },
                            onSelect = { viewModel.rules.value = rules.copy(matchAll = it) },
                        )
                    }
                    SettingsChoiceRow(
                        title = "Order",
                        options = SmartOrder.entries,
                        selected = rules.order,
                        label = { it.label },
                        onSelect = { viewModel.rules.value = rules.copy(order = it) },
                    )
                    SettingsChoiceRow(
                        title = "Limit",
                        options = listOf(0, 25, 50, 100, 250, 500),
                        selected = rules.limit,
                        label = { if (it == 0) "No limit" else songs(it) },
                        onSelect = { viewModel.rules.value = rules.copy(limit = it) },
                        divider = false,
                    )
                }
            }
            item(key = "save") {
                SettingsSection(footer = matching?.let { "Matches ${songs(it)} right now." }) {
                    SettingsActionRow(title = "Save", enabled = name.isNotBlank(), onClick = viewModel::save, divider = viewModel.id != null)
                    viewModel.id?.let { id ->
                        SettingsNavRow(title = "Open playlist", onClick = { navController.navigate("local_playlist/$id") })
                        SettingsActionRow(title = "Delete", destructive = true, onClick = { deleting = true }, divider = false)
                    }
                }
            }
        }
        item(key = "tail") { SettingsTailSpace() }
    }
}
