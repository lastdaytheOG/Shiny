

package com.shiny.music.ui.menu

import com.shiny.music.ui.utils.resize
import com.shiny.music.ui.component.MenuHeader
import androidx.compose.foundation.layout.fillMaxSize
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.shiny.music.LocalDatabase
import com.shiny.music.ui.liquid.share.shareSong
import com.shiny.music.LocalDownloadUtil
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.LocalSyncUtils
import com.shiny.music.R
import com.shiny.music.ui.liquid.LikeGlyph
import com.shiny.music.constants.ListItemHeight
import com.shiny.music.constants.ListThumbnailSize
import com.shiny.music.db.entities.ArtistEntity
import com.shiny.music.db.entities.Event
import com.shiny.music.db.entities.SpeedDialItem
import com.shiny.music.db.entities.PlaylistSong
import com.shiny.music.db.entities.Song
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.playback.ExoDownloadService
import com.shiny.music.playback.queues.YouTubeQueue
import com.shiny.music.ui.component.ListDialog
import com.shiny.music.ui.component.LocalBottomSheetPageState
import com.shiny.music.ui.component.Material3MenuGroup
import com.shiny.music.ui.liquid.preview.StopPreviewWithMenu
import com.shiny.music.ui.liquid.preview.previewMenuItem
import com.shiny.music.ui.liquid.sessions.startSession
import com.shiny.music.ui.liquid.sessions.startSessionItem
import com.shiny.music.ui.component.Material3MenuItemData
import com.shiny.music.ui.component.NewAction
import com.shiny.music.ui.component.NewActionGrid
import com.shiny.music.ui.component.SongListItem
import com.shiny.music.ui.component.TextFieldDialog
import com.shiny.music.utils.listItemShape
import com.shiny.music.ui.utils.ShowMediaInfo
import com.shiny.music.utils.rememberPreference
import com.shiny.music.viewmodels.CachePlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SongMenu(
    originalSong: Song,
    event: Event? = null,
    navController: NavController,
    playlistSong: PlaylistSong? = null,
    playlistBrowseId: String? = null,
    onDismiss: () -> Unit,
    isFromCache: Boolean = false,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    var activeSongId by rememberSaveable(originalSong.id) { mutableStateOf(originalSong.id) }
    val songState = database.song(activeSongId).collectAsState(initial = originalSong)
    val song = songState.value ?: originalSong
    val download by LocalDownloadUtil.current.getDownload(activeSongId)
        .collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()
    val syncUtils = LocalSyncUtils.current
    val scope = rememberCoroutineScope()
    var refetchIconDegree by remember { mutableFloatStateOf(0f) }

    val cacheViewModel = hiltViewModel<CachePlaylistViewModel>()

    StopPreviewWithMenu(song.id)

    val rotationAnimation by animateFloatAsState(
        targetValue = refetchIconDegree,
        animationSpec = tween(durationMillis = 800),
        label = "",
    )

    val isPinned by database.speedDialDao.isPinned(song.id).collectAsState(initial = false)

    val orderedArtists by produceState(initialValue = emptyList<ArtistEntity>(), song) {
        withContext(Dispatchers.IO) {
            val artistMaps = database.songArtistMap(song.id).sortedBy { it.position }
            val sorted = artistMaps.mapNotNull { map ->
                song.artists.firstOrNull { it.id == map.artistId }
            }
            value = sorted
        }
    }

    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val TextFieldValueSaver: Saver<TextFieldValue, *> = Saver(
        save = { it.text },
        restore = { text -> TextFieldValue(text, TextRange(text.length)) }
    )

    var titleField by rememberSaveable(song.id, song.song.title, stateSaver = TextFieldValueSaver) {
        mutableStateOf(TextFieldValue(song.song.title))
    }

    var artistField by rememberSaveable(song.id, song.artists.firstOrNull()?.name, stateSaver = TextFieldValueSaver) {
        mutableStateOf(TextFieldValue(song.artists.firstOrNull()?.name.orEmpty()))
    }

    if (showEditDialog) {
        TextFieldDialog(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.edit),
                    contentDescription = null
                )
            },
            title = {
                Text(text = stringResource(R.string.edit_song))
            },
            textFields = listOf(
                stringResource(R.string.song_title) to titleField,
                stringResource(R.string.artist_name) to artistField
            ),
            onTextFieldsChange = { index, newValue ->
                if (index == 0) titleField = newValue
                else artistField = newValue
            },
            onDoneMultiple = { values ->
                val newTitle = values[0]
                val newArtist = values[1]

                coroutineScope.launch {
                    database.query {
                        update(song.song.copy(title = newTitle))
                        val artist = song.artists.firstOrNull()
                        if (artist != null) {
                            update(artist.copy(name = newArtist))
                        }
                    }

                    showEditDialog = false
                    onDismiss()
                }
            },
            onDismiss = { showEditDialog = false }
        )
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showErrorPlaylistAddDialog by rememberSaveable {
        mutableStateOf(false)
    }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { browseId ->
                    YouTube.addToPlaylist(browseId, song.id)
                }
            }
            listOf(song.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        },
    )

    if (showErrorPlaylistAddDialog) {
        ListDialog(
            onDismiss = {
                showErrorPlaylistAddDialog = false
                onDismiss()
            },
        ) {
            item {
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.already_in_playlist)) },
                    leadingContent = {
                        Image(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier.size(ListThumbnailSize),
                        )
                    },
                    modifier = Modifier.clickable { showErrorPlaylistAddDialog = false },
                )
            }

            items(listOf(song)) { song ->
                SongListItem(song = song)
            }
        }
    }

    var showChooseVersionSheet by rememberSaveable {
        mutableStateOf(false)
    }

    ChooseVersionSheet(
        isVisible = showChooseVersionSheet,
        currentId = song.id,
        title = song.song.title,
        artist = song.artists.joinToString(", ") { it.name },
        albumId = song.song.albumId,
        albumName = song.album?.title ?: song.song.albumName,
        thumbnailUrl = song.song.thumbnailUrl,
        durationSec = song.song.duration,
        explicit = song.song.explicit,
        inLibrary = song.song.inLibrary != null,
        onSelect = { picked ->
            showChooseVersionSheet = false
            val oldId = song.id
            val isLocal = song.song.isLocal
            coroutineScope.launch {
                applyChosenSongVersion(
                    context = context,
                    database = database,
                    playerConnection = playerConnection,
                    oldSongId = oldId,
                    isLocal = isLocal,
                    picked = picked,
                    forcePlay = false,
                    oldTitle = song.song.title,
                    oldArtist = song.artists.joinToString(", ") { it.name },
                    oldDurationSec = song.song.duration,
                )
                if (!isLocal) {
                    activeSongId = picked.id
                } else {
                    onDismiss()
                }
            }
        },
        onDismiss = { showChooseVersionSheet = false },
    )

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }


    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
        ) {
            items(
                items = song.artists.distinctBy { it.id },
                key = { it.id },
            ) { artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(ListItemHeight)
                        .clickable {
                            navController.navigate("artist/${artist.id}")
                            showSelectArtistDialog = false
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = artist.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(ListThumbnailSize)
                                .clip(CircleShape),
                        )
                    }
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }

    MenuHeader(
        atmosphere = song.song.thumbnailUrl,
        title = song.song.title,
        subtitle = song.artists.joinToString(", ") { it.name },
        explicit = song.song.explicit,
        trailing = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable {
                        val s = song.song.toggleLike()
                        database.query { update(s) }
                        syncUtils.likeSong(s)
                    },
            ) {
                LikeGlyph(liked = song.song.liked, size = 24.dp)
            }
        },
    ) {
        coil3.compose.AsyncImage(
            model = song.song.thumbnailUrl?.resize(240, 240),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }

    val bottomSheetPageState = LocalBottomSheetPageState.current
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT


    val floating = com.shiny.music.ui.component.LocalFloatingSongMenu.current
    LazyColumn(
        contentPadding = PaddingValues(
            start = 0.dp,
            top = 0.dp,
            end = 0.dp,
            bottom = if (floating) 6.dp else 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        // download and play next are what people open this for, so they get the two cards
        item {
            NewActionGrid(
                actions = listOf(
                    when (download?.state) {
                        Download.STATE_COMPLETED -> NewAction(
                            icon = { Icon(painterResource(R.drawable.offline), contentDescription = null) },
                            text = stringResource(R.string.remove_download),
                            onClick = {
                                DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, song.id, false)
                            },
                        )
                        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> NewAction(
                            icon = { CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = LocalContentColor.current) },
                            text = stringResource(R.string.downloading),
                            onClick = {
                                DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, song.id, false)
                            },
                        )
                        else -> NewAction(
                            icon = { Icon(painterResource(R.drawable.download), contentDescription = null) },
                            text = stringResource(R.string.action_download),
                            onClick = {
                                val downloadRequest = DownloadRequest
                                    .Builder(song.id, song.id.toUri())
                                    .setCustomCacheKey(song.id)
                                    .setData(song.song.title.toByteArray())
                                    .build()
                                DownloadService.sendAddDownload(context, ExoDownloadService::class.java, downloadRequest, false)
                            },
                        )
                    },
                    NewAction(
                        icon = { Icon(painterResource(R.drawable.playlist_play), contentDescription = null) },
                        text = stringResource(R.string.play_next),
                        onClick = {
                            onDismiss()
                            playerConnection.playNext(song.toMediaItem())
                        },
                    ),
                ),
                columns = 2,
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(10.dp)) }

        item {
            Material3MenuGroup(
                items = listOf(
                    previewMenuItem(song.toMediaMetadata()) {
                        onDismiss()
                        playerConnection.playQueue(
                            com.shiny.music.playback.queues.ListQueue(title = song.song.title, items = listOf(song.toMediaItem())),
                        )
                    },
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.add_to_queue)) },
                        icon = { Icon(painterResource(R.drawable.queue_music), contentDescription = null) },
                        onClick = {
                            onDismiss()
                            playerConnection.addToQueue(song.toMediaItem())
                        },
                    ),
                    startSessionItem {
                        onDismiss()
                        playerConnection.startSession(song.toMediaItem())
                    },
                ),
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = listOfNotNull(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.add_to_an_playlist)) },
                        icon = { Icon(painterResource(R.drawable.playlist_add), contentDescription = null) },
                        onClick = { showChoosePlaylistDialog = true },
                    ),
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.share)) },
                        icon = { Icon(painterResource(R.drawable.share), contentDescription = null) },
                        onClick = {
                            context.shareSong(song.toMediaMetadata())
                            onDismiss()
                        },
                    ),
                    song.song.albumId?.let { albumId ->
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.view_album)) },
                            description = { Text(song.album?.title ?: song.song.albumName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            icon = { Icon(painterResource(R.drawable.album), contentDescription = null) },
                            onClick = {
                                onDismiss()
                                navController.navigate("album/$albumId")
                            },
                        )
                    },
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.view_artist)) },
                        description = { Text(song.artists.joinToString { it.name }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(painterResource(R.drawable.artist), contentDescription = null) },
                        onClick = {
                            if (song.artists.size == 1) {
                                navController.navigate("artist/${song.artists[0].id}")
                                onDismiss()
                            } else {
                                showSelectArtistDialog = true
                            }
                        },
                    ),
                ),
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.edit)) },
                        icon = { Icon(painterResource(R.drawable.edit), contentDescription = null) },
                        onClick = { showEditDialog = true },
                    ),
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.liquid_play)) },
                        icon = { Icon(painterResource(R.drawable.play), contentDescription = null) },
                        onClick = {
                            onDismiss()
                            playerConnection.playQueue(
                                com.shiny.music.playback.queues.ListQueue(
                                    title = song.song.title,
                                    items = listOf(song.toMediaItem()),
                                ),
                            )
                        },
                    ),
                ),
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.start_radio)) },
                        icon = { Icon(painterResource(R.drawable.radio), contentDescription = null) },
                        onClick = {
                            onDismiss()
                            playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                        },
                    ),
                ),
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = buildList {
                    add(
                        Material3MenuItemData(
                            title = { 
                                Text(
                                    text = stringResource(if (isPinned) R.string.unpin_from_speed_dial else R.string.pin_to_speed_dial) 
                                ) 
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(if (isPinned) R.drawable.remove else R.drawable.add),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                coroutineScope.launch(Dispatchers.IO) {
                                    if (isPinned) {
                                        database.speedDialDao.delete(song.id)
                                    } else {
                                        database.speedDialDao.insert(
                                            SpeedDialItem(
                                                id = song.id,
                                                title = song.song.title,
                                                subtitle = song.artists.joinToString(", ") { it.name },
                                                thumbnailUrl = song.thumbnailUrl,
                                                type = "SONG",
                                                explicit = song.song.explicit
                                            )
                                        )
                                    }
                                }
                                onDismiss()
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = {
                                Text(
                                    text = stringResource(
                                        if (song.song.inLibrary == null) R.string.add_to_library
                                        else R.string.remove_from_library
                                    )
                                )
                            },
                            description = { Text(text = stringResource(R.string.add_to_library_desc)) },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        if (song.song.inLibrary == null) R.drawable.library_add
                                        else R.drawable.library_add_check
                                    ),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                val currentSong = song.song
                                val isInLibrary = currentSong.inLibrary != null
                                val token =
                                    if (isInLibrary) currentSong.libraryRemoveToken else currentSong.libraryAddToken

                                token?.let {
                                    coroutineScope.launch {
                                        YouTube.feedback(listOf(it))
                                    }
                                }

                                database.query {
                                    update(song.song.toggleLibrary())
                                }
                            }
                        )
                    )
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.choose_different_version)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.tune),
                                    contentDescription = null,
                                )
                            },
                            onClick = { showChooseVersionSheet = true },
                        )
                    )
                    if (event != null) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.remove_from_history)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.delete),
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    onDismiss()
                                    database.query {
                                        delete(event)
                                    }
                                }
                            )
                        )
                    }
                    if (playlistSong != null) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.remove_from_playlist)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.delete),
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    database.transaction {
                                        val currentMap = playlistSongMapEntry(playlistSong.map.playlistId, song.id) ?: playlistSong.map
                                        coroutineScope.launch {
                                            playlistBrowseId?.let { playlistId ->
                                                if (currentMap.setVideoId != null) {
                                                    YouTube.removeFromPlaylist(
                                                        playlistId,
                                                        currentMap.songId,
                                                        currentMap.setVideoId!!
                                                    )
                                                }
                                            }
                                        }
                                        move(
                                            currentMap.playlistId,
                                            currentMap.position,
                                            Int.MAX_VALUE
                                        )
                                        delete(currentMap.copy(position = Int.MAX_VALUE))
                                    }
                                    onDismiss()
                                }
                            )
                        )
                    }
                    if (isFromCache) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.remove_from_cache)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.delete),
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    onDismiss()
                                    cacheViewModel.removeSongFromCache(song.id)
                                }
                            )
                        )
                    }
                }
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            val exportable = com.shiny.music.export.AudioExporter.isEligible(song.id)
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = "Export as MP3") },
                        description = { Text(text = if (exportable) "Save a copy and share it" else "Not available for this song") },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.file_export),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            onDismiss()
                            val started = com.shiny.music.export.AudioExporter.start(
                                context,
                                com.shiny.music.export.AudioExporter.Request(
                                    songId = song.id,
                                    title = song.song.title,
                                    artist = song.artists.joinToString(", ") { it.name },
                                    album = song.song.albumName,
                                    thumbnailUrl = song.song.thumbnailUrl,
                                ),
                            )
                            if (!started) {
                                android.widget.Toast.makeText(context, com.shiny.music.export.AudioExporter.UNSUPPORTED_SOURCE, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                )
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                glyphs = com.shiny.music.ui.component.MenuGlyphs.Leading,
                items = listOf(
                    Material3MenuItemData(
                        title = { Text("Set as ringtone") },
                        description = { Text("Pick the part you like") },
                        icon = { Icon(painterResource(R.drawable.music_note), contentDescription = null) },
                        onClick = {
                            onDismiss()
                            com.shiny.music.export.RingtoneStudio.open(
                                com.shiny.music.export.AudioExporter.Request(
                                        songId = song.id,
                                        title = song.song.title,
                                        artist = song.artists.joinToString(", ") { it.name },
                                        album = song.song.albumName,
                                        thumbnailUrl = song.song.thumbnailUrl,
                                    ),
                            )
                        },
                    ),
                ),
            )
        }

        if (!floating) item { Spacer(modifier = Modifier.height(12.dp)) }

        item {
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.details)) },
                        icon = { Icon(painterResource(R.drawable.info), contentDescription = null) },
                        onClick = {
                            onDismiss()
                            bottomSheetPageState.show {
                                ShowMediaInfo(song.id)
                            }
                        },
                    ),
                ),
            )
        }
    }
}
