package com.shiny.music.ui.liquid.library

import com.shiny.music.models.toMediaMetadata

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.border
import com.shiny.music.constants.DataSaverEnabledKey
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.shiny.music.ui.component.CreatePlaylistDialog
import com.shiny.music.viewmodels.LibrarySongsViewModel
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.home.HomeCard
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.music.innertube.utils.parseCookieString
import com.shiny.music.R
import com.shiny.music.constants.InnerTubeCookieKey
import com.shiny.music.constants.ListenTogetherInTopBarKey
import com.shiny.music.db.entities.Playlist
import com.shiny.music.db.entities.Song
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.EmptyState
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.LiquidIcons
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SongRow
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.rememberListState
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference
import com.shiny.music.viewmodels.ImportedService
import com.shiny.music.viewmodels.LibraryCovers
import com.shiny.music.viewmodels.LibraryHit
import com.shiny.music.viewmodels.LibraryHomeViewModel
import com.shiny.music.viewmodels.LibraryPin

internal enum class LibraryTab(val label: Int, val hint: Int) {
    All(R.string.library_tab_all, R.string.library_search_all),
    Playlists(R.string.playlists, R.string.library_search_playlists),
    Albums(R.string.albums, R.string.library_search_albums),
    Artists(R.string.artists, R.string.library_search_artists),
    Songs(R.string.songs, R.string.liquid_search_songs),
    Downloads(R.string.home_tile_downloads, R.string.shiny_search_downloads),
    Device(R.string.shiny_device, R.string.liquid_search_device),
    Cached(R.string.cached, R.string.library_search_cached),
    Imported(R.string.library_tab_imported, R.string.library_search_imported);

    val offline get() = this == Downloads || this == Device || this == Cached
    val parent get() = if (this == Imported) Playlists else All
}

private val categories = listOf(LibraryTab.All, LibraryTab.Playlists, LibraryTab.Albums, LibraryTab.Artists, LibraryTab.Songs)
private val offlineTabs = listOf(LibraryTab.Downloads, LibraryTab.Device, LibraryTab.Cached)


@Composable
fun LibraryHomeScreen(
    navController: NavController,
    accountImageUrl: String? = null,
    viewModel: LibraryHomeViewModel = hiltViewModel(),
) {
    val actions = rememberLiquidActions(navController) ?: return
    val query by viewModel.query.collectAsState()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = LibraryTab.entries[tabIndex]
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val loggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    val state = rememberListState(viewModel.scroll)
    val scope = rememberCoroutineScope()
    val reveal = remember { Animatable(1f) }
    var searching by remember { mutableStateOf(false) }
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    val seenTab = remember { intArrayOf(tabIndex) }

    LaunchedEffect(tabIndex, instant) {
        if (instant) reveal.snapTo(1f)
        if (seenTab[0] == tabIndex) return@LaunchedEffect
        seenTab[0] = tabIndex
        if (!instant) {
            reveal.snapTo(.16f)
            reveal.animateTo(1f, tween(235))
        }
    }
    val progress = { reveal.value }

    var addMenu by remember { mutableStateOf(false) }
    var create by rememberSaveable { mutableStateOf(false) }
    if (create) CreatePlaylistDialog(onDismiss = { create = false })
    val tabs = if (tab.offline) offlineTabs else categories
    val placeholder = stringResource(tab.hint)
    val tabLabels = tabs.map { stringResource(it.label) }
    fun select(next: LibraryTab) {
        if (next != tab) {
            tabIndex = next.ordinal
            state.requestScrollToItem(0)
        }
    }
    BackHandler(enabled = tab != LibraryTab.All && !searching && query.isBlank()) { select(tab.parent) }
    val available = com.shiny.music.ui.liquid.LocalOffline.current
    val songs = if (available != null && (tab.offline || tab == LibraryTab.Songs)) {
        remember(available, tab) {
            when (tab) {
                LibraryTab.Downloads -> available.savedSongs
                LibraryTab.Device -> available.deviceSongs
                LibraryTab.Cached -> available.cachedSongs
                else -> available.songs
            }
        }
    } else when (tab) {
        LibraryTab.Device -> viewModel.localSongs.collectAsStateWithLifecycle().value
        LibraryTab.Downloads -> viewModel.downloads.collectAsStateWithLifecycle().value
        LibraryTab.Cached -> viewModel.cachedSongs.collectAsStateWithLifecycle().value
        LibraryTab.Songs -> hiltViewModel<LibrarySongsViewModel>().everySong.collectAsStateWithLifecycle().value
        else -> null
    }
    val shown = remember(songs, query) { songs?.matching(query) }
    // kept as State and read inside the rows, so a song change only redraws rows and not the whole tab
    val nowPlaying = actions.playerConnection.mediaMetadata.collectAsState()
    val isPlaying = actions.playerConnection.isPlaying.collectAsState()
    val haptics = LocalHapticFeedback.current
    val rows = SongRows(
        songs = shown,
        activeId = { nowPlaying.value?.id },
        isPlaying = { isPlaying.value },
        actions = actions,
        queueTitle = stringResource(tab.label),
        held = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
    )

    val saver by rememberPreference(DataSaverEnabledKey, false)
    val cover = when (tab) {
        LibraryTab.All, LibraryTab.Albums, LibraryTab.Artists, LibraryTab.Playlists -> viewModel.covers.collectAsStateWithLifecycle().value.libraryCover()
        LibraryTab.Songs, LibraryTab.Device, LibraryTab.Downloads, LibraryTab.Cached -> remember(songs) {
            songs?.asSequence()?.take(24)?.firstNotNullOfOrNull { it.thumbnailUrl }
        }
        LibraryTab.Imported -> {
            val services by viewModel.imported.collectAsStateWithLifecycle()
            remember(services) { services.firstNotNullOfOrNull { it.covers.firstOrNull() } }
        }
    }
    val lighting = rememberLibraryLighting(cover, saver)
    CompositionLocalProvider(LocalLibraryLighting provides lighting) {
        val q = query.trim()
        val categoryHits = when (tab) {
            LibraryTab.Playlists -> {
                val list by viewModel.playlists.collectAsStateWithLifecycle()
                remember(list, q) { list.filter { it.title.contains(q, true) }.map { LibraryHit.PlaylistHit(it) } }
            }
            LibraryTab.Albums -> {
                val list by viewModel.libraryAlbums.collectAsStateWithLifecycle()
                remember(list, q) { list.filter { it.title.contains(q, true) }.map { LibraryHit.AlbumHit(it) } }
            }
            LibraryTab.Artists -> {
                val list by viewModel.libraryArtists.collectAsStateWithLifecycle()
                remember(list, q) { list.filter { it.title.contains(q, true) }.map { LibraryHit.ArtistHit(it) } }
            }
            else -> emptyList()
        }
        val badges = if (tab == LibraryTab.Playlists) {
            val sources by viewModel.imported.collectAsStateWithLifecycle()
            remember(sources) { sources.flatMap { service -> service.playlists.map { it.id to service.name } }.toMap() }
        } else emptyMap()
        LibraryScaffold(
            title = stringResource(if (tab.offline) R.string.shiny_offline else if (tab == LibraryTab.Imported) tab.label else R.string.liquid_library),
            avatarExtra = 48.dp,
            state = state,
            query = query,
            onQueryChange = { viewModel.query.value = it },
            placeholder = placeholder,
            scrollToTopSignal = navController,
            fieldLeading = { Icon(Icons.Rounded.Search, null, tint = Liquid.colors.secondaryLabel, modifier = Modifier.size(21.dp)) },
            onFieldFocus = { searching = it },
            collapsed = searching,
            compactSearch = true,
            avatar = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        androidx.compose.material3.IconButton(onClick = { addMenu = true }) {
                            Icon(Icons.Rounded.Add, stringResource(R.string.shiny_library_add), tint = Liquid.colors.accent)
                        }
                        DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false },
                            containerColor = Liquid.colors.sheetBackground, shape = RoundedCornerShape(20.dp)) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.liquid_new_playlist)) },
                                onClick = { addMenu = false; create = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.library_import_action)) },
                                onClick = { addMenu = false; navController.navigate("settings/spotify_import") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.scan_device)) },
                                onClick = { addMenu = false; navController.navigate("local_songs") })
                        }
                    }
                    LibraryAvatar(if (loggedIn) accountImageUrl else null) { navController.navigate("hub") }
                }
            },
            below = {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = PageMargin),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (tab.offline || tab == LibraryTab.Imported) {
                        Text(stringResource(tab.parent.label), color = Liquid.colors.accent,
                            modifier = Modifier.clickable { select(tab.parent) }.padding(end = 14.dp, top = 10.dp, bottom = 10.dp))
                    }
                    if (tab != LibraryTab.Imported) LibraryChips(tabLabels, tabs.indexOf(tab),
                        onSelect = { select(tabs[it]) })
                }
            },
        ) {
            when (tab) {
                LibraryTab.All -> if (query.isBlank()) {
                    allTab(viewModel, navController, actions, progress, ::select, { create = true })
                } else searchHits(viewModel, actions, navController, query)
                LibraryTab.Playlists, LibraryTab.Artists, LibraryTab.Albums ->
                    categoryTab(tab, categoryHits, badges, actions, navController) { select(LibraryTab.Imported) }
                LibraryTab.Songs, LibraryTab.Downloads, LibraryTab.Device -> {
                    val route = when (tab) {
                        LibraryTab.Songs -> if (available == null) "library/songs" else "offline_music"
                        LibraryTab.Downloads -> "auto_playlist/downloaded"
                        else -> "local_songs"
                    }
                    item("collection_action") {
                        CollectionRow(stringResource(if (tab == LibraryTab.Device) R.string.scan_device else R.string.liquid_see_all),
                            if (tab == LibraryTab.Device) Icons.Rounded.PhoneAndroid else Icons.AutoMirrored.Rounded.QueueMusic) {
                            navController.navigate(route)
                        }
                    }
                    songListSection(tab.name, tab.label, R.string.shiny_empty_collection, songs?.isEmpty(), query, rows, progress)
                }
                LibraryTab.Cached -> cachedTab(viewModel, navController, progress, query, rows, songs)
                LibraryTab.Imported -> importedTab(viewModel, navController, progress, query)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryAvatar(imageUrl: String?, onClick: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(R.string.settings)
    Box(
        Modifier
            .size(38.dp)
            .pressScale(interaction, 0.9f)
            .clip(CircleShape)
            .background(colors.gray5)
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (imageUrl != null) {
            Artwork(model = imageUrl, shape = CircleShape, modifier = Modifier.fillMaxSize(), placeholder = Icons.Rounded.Person)
        } else {
            Icon(Icons.Rounded.Person, null, tint = colors.gray, modifier = Modifier.size(24.dp))
        }
    }
}

private fun LazyListScope.allTab(
    viewModel: LibraryHomeViewModel,
    navController: NavController,
    actions: LiquidActions,
    progress: () -> Float,
    select: (LibraryTab) -> Unit,
    create: () -> Unit,
) {
    item(key = "all_body", contentType = "all_body") {
        val sizes = rememberLibraryArtSizes()
        val saver by rememberPreference(DataSaverEnabledKey, false)
        val coverPx = if (saver) 320 else 544
        val overview = viewModel.overview.collectAsStateWithLifecycle().value ?: return@item
        val offline = com.shiny.music.ui.liquid.LocalOffline.current
        val counts = overview.counts
        val songCount = overview.total
        val deviceCount = overview.device
        val covers by viewModel.covers.collectAsState()
        val pins by viewModel.pins.collectAsState()
        val empty = offline?.songs.isNullOrEmpty() && songCount == 0 && counts.albums == 0 && counts.artists == 0 &&
            counts.playlists == 0 && counts.liked == 0 && pins.isEmpty() && counts.downloaded == 0 && deviceCount == 0

        Column {
            var order = 0
            if (offline != null && offline.songs.isNotEmpty()) {
                val device = remember(offline) { offline.deviceSongs }
                LibrarySectionTitle("Available offline")
                Spacer(Modifier.height(12.dp))
                LibraryCardGrid(count = 4, modifier = Modifier.libraryReveal(progress, order++).libraryGlow()) { i, mod ->
                    val (title, songs, target) = when (i) {
                        0 -> Triple("All offline", offline.songs, LibraryTab.Songs)
                        1 -> Triple(stringResource(R.string.home_tile_downloads), offline.savedSongs, LibraryTab.Downloads)
                        2 -> Triple(stringResource(R.string.shiny_device), device, LibraryTab.Device)
                        else -> Triple(stringResource(R.string.cached), offline.cachedSongs, LibraryTab.Cached)
                    }
                    LibraryCategoryCard(title, songs.size, songs.take(3).mapNotNull { it.thumbnailUrl }, { select(target) }, mod)
                }
                Spacer(Modifier.height(18.dp))
            }
            if (pins.isNotEmpty()) {
                Column(Modifier.libraryReveal(progress, order++)) {
                    LibrarySectionTitle(stringResource(R.string.library_pinned))
                    Spacer(Modifier.height(12.dp))
                    val pinHaptics = LocalHapticFeedback.current
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = PageMargin),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(pins, key = { it.key }) { pin ->
                            val title = when (pin) {
                                is LibraryPin.Saved -> pin.item.title
                                is LibraryPin.PinnedPlaylist -> pin.playlist.title
                            }
                            HomeCard(
                                title = title, subtitle = null, artwork = pin.thumbnail?.resize(coverPx, coverPx),
                                width = sizes.pinned,
                                badge = { LibraryShelfEdge(sizes.pinned) },
                                onClick = { openPin(pin, actions, navController) },
                                onLongClick = {
                                    pinHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuPin(pin, actions)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            if (empty) {
                EmptyState(
                    icon = Icons.Rounded.LibraryMusic,
                    title = stringResource(R.string.liquid_library_empty_title),
                    message = stringResource(R.string.liquid_library_empty_message),
                    modifier = Modifier.libraryReveal(progress, order++),
                )
                LibraryCardGrid(count = 4) { index, mod ->
                    val labels = listOf(R.string.shiny_find_music, R.string.liquid_new_playlist,
                        R.string.library_import_action, R.string.scan_device)
                    val icons = listOf(Icons.Rounded.Search, Icons.Rounded.Add, Icons.Rounded.PlaylistAdd, Icons.Rounded.PhoneAndroid)
                    LibraryShortcutCard(stringResource(labels[index]), "", icons[index], {
                        when (index) {
                            0 -> navController.navigate(com.shiny.music.ui.screens.Screens.Search.route)
                            1 -> create()
                            2 -> navController.navigate("settings/spotify_import")
                            else -> navController.navigate("local_songs")
                        }
                    }, mod)
                }
                CollectionRow(stringResource(R.string.shiny_offline), Icons.Rounded.Download) { select(LibraryTab.Downloads) }
            } else {
                val preview by viewModel.recentPreview.collectAsStateWithLifecycle()
                val recent = remember(preview, offline) { if (offline == null) preview else preview.filter { it.id in offline.ids } }
                if (offline == null || offline.songs.isEmpty()) LibraryCardGrid(count = 4, modifier = Modifier.libraryReveal(progress, order++).libraryGlow()) { index, mod ->
                    when (index) {
                        0 -> LibraryCategoryCard(stringResource(R.string.liquid_liked_songs), counts.liked, covers.liked,
                            { navController.navigate("auto_playlist/liked") }, mod)
                        1 -> LibraryCategoryCard(stringResource(R.string.home_tile_downloads), counts.downloaded, covers.downloaded,
                            { select(LibraryTab.Downloads) }, mod)
                        2 -> LibraryCategoryCard(stringResource(R.string.shiny_device), deviceCount, covers.device,
                            { select(LibraryTab.Device) }, mod)
                        else -> LibraryCategoryCard(stringResource(R.string.liquid_recently_added), songCount,
                            recent.take(3).mapNotNull { it.thumbnailUrl }, { navController.navigate("library/added") }, mod)
                    }
                }
                if (recent.isNotEmpty()) {
                    val recentTitle = stringResource(R.string.liquid_recently_added)
                    Column(Modifier.libraryReveal(progress, order++).padding(top = 22.dp)) {
                        Row(Modifier.fillMaxWidth().clickable { navController.navigate("library/added") }
                            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LibrarySectionTitle(recentTitle, Modifier.weight(1f))
                            Icon(Icons.Rounded.ChevronRight, null, tint = Liquid.colors.secondaryLabel,
                                modifier = Modifier.padding(end = PageMargin))
                        }
                        LazyRow(contentPadding = PaddingValues(horizontal = PageMargin, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(recent, key = { _, it -> it.id }) { index, song ->
                                HomeCard(
                                    title = song.title, subtitle = song.artists.joinToString { it.name },
                                    artwork = song.thumbnailUrl?.resize(coverPx, coverPx), songId = song.id,
                                    width = sizes.recent, badge = { LibraryShelfEdge(sizes.recent) },
                                    onClick = {
                                        if (actions.playerConnection.mediaMetadata.value?.id == song.id) actions.togglePlayPause()
                                        else actions.playSongs(recentTitle, recent, index)
                                    },
                                    onLongClick = { actions.menu(song) },
                                )
                            }
                        }
                    }
                }

            }
            Spacer(Modifier.height(26.dp))
            Column(Modifier.libraryReveal(progress, order)) {
                LibraryCapsLabel(stringResource(R.string.library_more))
                Spacer(Modifier.height(10.dp))
                val shortcuts = buildList {
                    add(Shortcut(R.string.liquid_history, Icons.Rounded.History, "history"))
                    add(Shortcut(R.string.liquid_stats, Icons.Rounded.BarChart, "stats"))
                }
                shortcuts.forEach { shortcut ->
                    CollectionRow(
                        title = stringResource(shortcut.title),
                        icon = shortcut.icon,
                        onClick = { navController.navigate(shortcut.route) },
                    )
                }
            }
        }
    }
}

private class Shortcut(val title: Int, val icon: ImageVector, val route: String)

@Composable
internal fun CategoryCards(
    playlistCount: Int,
    songCount: Int,
    albumCount: Int,
    artistCount: Int,
    covers: LibraryCovers,
    navController: NavController,
    modifier: Modifier,
) {
    val entries = listOf(
        Triple(stringResource(R.string.songs), songCount to covers.songs, "library/songs"),
        Triple(stringResource(R.string.playlists), playlistCount to covers.playlists, "library/playlists"),
        Triple(stringResource(R.string.albums), albumCount to covers.albums, "library/albums"),
        Triple(stringResource(R.string.artists), artistCount to covers.artists, "library/artists"),
    )
    val saver by rememberPreference(DataSaverEnabledKey, false)
    val layered = remember(covers) {
        listOf(covers.songs, covers.playlists, covers.albums, covers.artists).any { list -> list.filter { it.isNotBlank() }.distinct().size > 1 }
    }
    val reveal = if (saver || !layered) 0.dp else rememberLibraryArtSizes().reveal
    Column(modifier.libraryGlow()) {
        val icons = listOf(Icons.Rounded.MusicNote, Icons.AutoMirrored.Rounded.QueueMusic, Icons.Rounded.Album, Icons.Rounded.Person)
        entries.forEachIndexed { index, (title, data, route) ->
            CollectionRow(title, icons[index], data.first, data.second, route == "library/artists", reveal, saver) {
                navController.navigate(route)
            }
        }
    }
}

@Composable
private fun CollectionRow(
    title: String,
    icon: ImageVector,
    count: Int? = null,
    covers: List<String> = emptyList(),
    round: Boolean = false,
    reveal: Dp = 0.dp,
    saver: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val press = libraryPress(interaction)
    Row(
        Modifier.fillMaxWidth().libraryScale(press, .014f)
            .clickable(interaction, rememberRowHighlight(), role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = PageMargin, vertical = if (count == null) 15.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (count != null) {
            CategoryArtwork(covers, icon, round, reveal, saver, press)
        } else Icon(icon, null, tint = colors.secondaryLabel, modifier = Modifier.size(23.dp))
        Text(title, style = LiquidTypography.body, color = colors.label, modifier = Modifier.weight(1f))
        if (count != null) Text(java.text.NumberFormat.getIntegerInstance().format(count),
            style = LiquidTypography.subheadline, color = colors.secondaryLabel)
        Icon(Icons.Rounded.ChevronRight, null, tint = colors.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun LikedCollection(count: Int, covers: List<String>, modifier: Modifier, onClick: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val press = libraryPress(interaction)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val lighting = LocalLibraryLighting.current
    val sizes = rememberLibraryArtSizes()
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.padding(horizontal = PageMargin).padding(top = 12.dp).fillMaxWidth()
            .libraryScale(press, .024f)
            .clip(shape)
            .libraryDepth()
            .border(.75.dp, colors.panelRim, shape)
            .clickable(interaction, rememberRowHighlight(), role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = (88.dp - sizes.liked) / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Favorite, null, tint = lighting?.light?.heart ?: colors.accent, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.liquid_liked_songs), style = LiquidTypography.headline, color = colors.label)
            Text(java.text.NumberFormat.getIntegerInstance().format(count), style = LiquidTypography.subheadline,
                color = colors.secondaryLabel)
        }
        Box(Modifier.coverStackLayer()) {
            val stack = remember(covers) { covers.distinct().take(3).asReversed().map { it.resize(240, 240) } }
            stack.forEachIndexed { i, cover ->
                val depth = stack.lastIndex - i
                Artwork(cover, shape = RoundedCornerShape(12.dp), hairline = true,
                    modifier = Modifier.padding(end = sizes.overlapStep * i).size(sizes.liked).align(Alignment.CenterEnd)
                        .graphicsLayer {
                            val p = press()
                            scaleX = 1f - depth * .045f
                            scaleY = scaleX
                            rotationZ = direction * depth * (2.4f + 1.5f * p)
                            translationX = direction * depth * p * 2.dp.toPx()
                        })
            }
        }
    }
}

private fun openPin(pin: LibraryPin, actions: LiquidActions, navController: NavController) {
    when (pin) {
        is LibraryPin.PinnedPlaylist -> navController.navigate("local_playlist/${pin.playlist.id}")
        is LibraryPin.Saved -> runCatching { pin.item.toYTItem() }.getOrNull()?.let(actions::open)
    }
}

private fun menuPin(pin: LibraryPin, actions: LiquidActions) {
    when (pin) {
        is LibraryPin.PinnedPlaylist -> actions.menu(pin.playlist)
        is LibraryPin.Saved -> runCatching { pin.item.toYTItem() }.getOrNull()?.let(actions::menu)
    }
}

private fun LazyListScope.searchHits(
    viewModel: LibraryHomeViewModel,
    actions: LiquidActions,
    navController: NavController,
    query: String,
) {
    item(key = "hits", contentType = "hits") {
        val hits by viewModel.hits.collectAsState()
        val haptics = LocalHapticFeedback.current
        val held = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
        val nowPlaying by actions.playerConnection.mediaMetadata.collectAsState()
        val isPlaying by actions.playerConnection.isPlaying.collectAsState()
        if (hits.isEmpty()) {
            LibraryEmptyLine(stringResource(R.string.library_no_results, query.trim()))
            return@item
        }
        Column {
            hits.forEach { hit ->
                when (hit) {
                    is LibraryHit.SongHit -> SongRow(
                        swipe = androidx.compose.runtime.remember(hit.song) { hit.song.toMediaMetadata() },
                        title = hit.song.title,
                        subtitle = hit.song.artists.joinToString { it.name },
                        artwork = hit.song.thumbnailUrl,
                        isActive = hit.song.id == nowPlaying?.id,
                        isPlaying = isPlaying,
                        explicit = hit.song.song.explicit,
                        onClick = {
                            if (hit.song.id == nowPlaying?.id) actions.togglePlayPause() else actions.open(hit.song)
                        },
                        onLongClick = { held(); actions.menu(hit.song) },
                    )
                    is LibraryHit.ArtistHit -> LibraryItemRow(
                        title = hit.artist.title,
                        subtitle = stringResource(R.string.library_kind_artist),
                        artwork = hit.artist.thumbnailUrl?.resize(240, 240),
                        round = true,
                        onClick = { navController.navigate("artist/${hit.artist.id}") },
                        onLongClick = { actions.menu(hit.artist) },
                    )
                    is LibraryHit.AlbumHit -> LibraryItemRow(
                        title = hit.album.title,
                        subtitle = listOf(stringResource(R.string.library_kind_album), hit.album.artists.joinToString { it.name })
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        artwork = hit.album.thumbnailUrl?.resize(240, 240),
                        onClick = { actions.open(hit.album) },
                        onLongClick = { actions.menu(hit.album) },
                    )
                    is LibraryHit.PlaylistHit -> LibraryItemRow(
                        title = hit.playlist.title,
                        subtitle = stringResource(R.string.library_kind_playlist) + " · " +
                            pluralStringResource(R.plurals.liquid_songs_count, hit.playlist.songCount, hit.playlist.songCount),
                        artwork = hit.playlist.thumbnails.firstOrNull(),
                        onClick = { navController.navigate("local_playlist/${hit.playlist.id}") },
                        onLongClick = { actions.menu(hit.playlist) },
                    )
                }
            }
        }
    }
}

private fun List<Song>.matching(query: String): List<Song> {
    val q = query.trim()
    if (q.isBlank()) return this
    return filter { song -> song.title.contains(q, true) || song.artists.any { it.name.contains(q, true) } }
}

private class SongRows(
    val songs: List<Song>?,
    val activeId: () -> String?,
    val isPlaying: () -> Boolean,
    val actions: LiquidActions,
    val queueTitle: String,
    val held: () -> Unit,
)

private fun LazyListScope.categoryTab(
    tab: LibraryTab, hits: List<LibraryHit>, badges: Map<String, String>,
    actions: LiquidActions, nav: NavController, imported: () -> Unit,
) {
    val route = when (tab) {
        LibraryTab.Playlists -> "library/playlists"
        LibraryTab.Albums -> "library/albums"
        else -> "library/artists"
    }
    item("category_tools") {
        Column {
            if (tab == LibraryTab.Playlists) CollectionRow(stringResource(R.string.library_tab_imported),
                Icons.Rounded.PlaylistAdd, onClick = imported)
            CollectionRow(stringResource(R.string.liquid_see_all), Icons.AutoMirrored.Rounded.QueueMusic) {
                nav.navigate(route)
            }
        }
    }
    if (hits.isEmpty()) item { LibraryEmptyLine(stringResource(R.string.shiny_empty_collection)) }
    items(hits, key = { it.key }) { hit ->
        when (hit) {
            is LibraryHit.PlaylistHit -> LibraryItemRow(
                title = hit.playlist.title,
                subtitle = listOfNotNull(badges[hit.playlist.id], pluralStringResource(R.plurals.liquid_songs_count,
                    hit.playlist.songCount, hit.playlist.songCount)).joinToString(" · "),
                artwork = hit.playlist.thumbnails.firstOrNull(),
                onClick = { nav.navigate("local_playlist/" + hit.playlist.id) }, onLongClick = { actions.menu(hit.playlist) })
            is LibraryHit.AlbumHit -> LibraryItemRow(hit.album.title, hit.album.artists.joinToString { it.name },
                hit.album.thumbnailUrl, { actions.open(hit.album) }, onLongClick = { actions.menu(hit.album) })
            is LibraryHit.ArtistHit -> LibraryItemRow(hit.artist.title, stringResource(R.string.library_kind_artist),
                hit.artist.thumbnailUrl, { nav.navigate("artist/" + hit.artist.id) }, round = true,
                onLongClick = { actions.menu(hit.artist) })
            else -> Unit
        }
    }
}

private fun LazyListScope.cachedTab(
    viewModel: LibraryHomeViewModel,
    navController: NavController,
    progress: () -> Float,
    query: String,
    rows: SongRows,
    cached: List<Song>?,
) {
    item(key = "cached_head", contentType = "cached_head") {
        val list = cached.orEmpty()
        Column {
            LibraryWideCard(
                title = stringResource(R.string.cached),
                count = cached?.size,
                covers = remember(list) { list.asSequence().mapNotNull { it.thumbnailUrl }.distinct().take(3).map { it.resize(300, 300) }.toList() },
                onClick = { navController.navigate("cache_playlist/cached") },
                modifier = Modifier
                    .padding(horizontal = PageMargin)
                    .libraryReveal(progress, 0),
            )
            Spacer(Modifier.height(14.dp))
            LibraryManagePill(
                text = stringResource(R.string.library_manage_cache),
                onClick = { navController.navigate("settings/storage") },
                modifier = Modifier.libraryReveal(progress, 1),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
    songListSection("cached", R.string.library_all_cached, R.string.library_cached_empty, cached?.isEmpty(), query, rows, progress)
}

private fun LazyListScope.songListSection(
    key: String,
    label: Int,
    emptyText: Int,
    empty: Boolean?,
    query: String,
    rows: SongRows,
    progress: () -> Float,
) {
    val shown = rows.songs ?: return
    item(key = "${key}_label", contentType = "song_label") {
        Column(Modifier.libraryReveal(progress, 3)) {
            when {
                empty == true -> LibraryEmptyLine(stringResource(emptyText))
                shown.isEmpty() -> LibraryEmptyLine(stringResource(R.string.library_no_results, query.trim()))
                else -> {
                    LibraryCapsLabel(stringResource(label))
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
    itemsIndexed(shown, key = { _, song -> "${key}_${song.id}" }, contentType = { _, _ -> "song" }) { index, song ->
        val active = rows.activeId() == song.id
        SongRow(
            swipe = androidx.compose.runtime.remember(song) { song.toMediaMetadata() },
            title = song.title,
            subtitle = song.artists.joinToString { it.name },
            artwork = song.thumbnailUrl,
            isActive = active,
            isPlaying = active && rows.isPlaying(),
            explicit = song.song.explicit,
            showSeparator = index != shown.lastIndex,
            modifier = Modifier.libraryReveal(progress, 4 + index.coerceAtMost(6)),
            onClick = {
                if (active) rows.actions.togglePlayPause() else rows.actions.playSongs(rows.queueTitle, shown, index)
            },
            onLongClick = { rows.held(); rows.actions.menu(song) },
        )
    }
}

private fun LazyListScope.importedTab(
    viewModel: LibraryHomeViewModel,
    navController: NavController,
    progress: () -> Float,
    query: String,
) {
    item(key = "imported_head", contentType = "imported_head") {
        val services by viewModel.imported.collectAsState()
        Column {
            LibraryHeroCard(
                title = stringResource(R.string.library_import_title),
                count = null,
                caption = stringResource(R.string.library_import_caption),
                action = stringResource(R.string.library_import_action),
                onClick = { navController.navigate("settings/spotify_import") },
                modifier = Modifier
                    .padding(horizontal = PageMargin)
                    .libraryReveal(progress, 0),
            )
            Spacer(Modifier.height(22.dp))
            Column(Modifier.libraryReveal(progress, 1)) {
                LibraryCapsLabel(stringResource(R.string.playlists))
                Spacer(Modifier.height(10.dp))
                LibraryCardGrid(count = services.size) { index, modifier ->
                    val service = services[index]
                    LibraryCategoryCard(
                        title = service.name,
                        count = service.playlists.size,
                        covers = remember(service) { service.covers.map { it.resize(240, 240) } },
                        onClick = { if (service.playlists.isEmpty()) navController.navigate("settings/spotify_import") },
                        modifier = modifier,
                    )
                }
            }
        }
    }
    item(key = "imported_lists", contentType = "imported_lists") {
        val services by viewModel.imported.collectAsState()
        Column(Modifier.libraryReveal(progress, 2)) {
            services.forEach { service -> ImportedServiceList(service, query, navController) }
            Spacer(Modifier.height(22.dp))
            LibraryManagePill(
                text = stringResource(R.string.library_manage_imports),
                onClick = { navController.navigate("settings/spotify_import") },
            )
        }
    }
}

@Composable
private fun ImportedServiceList(service: ImportedService, query: String, navController: NavController) {
    val shown = remember(service, query) {
        val q = query.trim()
        if (q.isBlank()) service.playlists else service.playlists.filter { it.title.contains(q, true) }
    }
    if (shown.isEmpty()) return
    Spacer(Modifier.height(24.dp))
    LibraryCapsLabel(stringResource(R.string.library_from, service.name))
    Spacer(Modifier.height(6.dp))
    shown.forEach { playlist -> PlaylistRow(playlist, navController) }
}

@Composable
private fun PlaylistRow(playlist: Playlist, navController: NavController) {
    LibraryItemRow(
        title = playlist.title,
        subtitle = pluralStringResource(R.plurals.liquid_songs_count, playlist.songCount, playlist.songCount),
        artwork = playlist.thumbnails.firstOrNull(),
        placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
        onClick = { navController.navigate("local_playlist/${playlist.id}") },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryItemRow(
    title: String,
    subtitle: String?,
    artwork: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    round: Boolean = false,
    artworkSize: Dp = 58.dp,
    placeholder: ImageVector = if (round) Icons.Rounded.Mic else Icons.AutoMirrored.Rounded.QueueMusic,
    leading: (@Composable () -> Unit)? = null,
    titleColor: androidx.compose.ui.graphics.Color = Liquid.colors.label,
) {
    val colors = Liquid.colors
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = rememberRowHighlight(),
                onClick = onClick,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
            )
            .padding(horizontal = PageMargin, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        } else {
            Artwork(
                model = artwork,
                shape = if (round) CircleShape else RoundedCornerShape(12.dp),
                placeholder = placeholder,
                modifier = Modifier.size(artworkSize),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Text(title, style = LiquidTypography.body, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = LiquidTypography.subheadline, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
