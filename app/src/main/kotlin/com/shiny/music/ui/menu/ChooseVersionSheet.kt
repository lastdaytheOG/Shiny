package com.shiny.music.ui.menu

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.Album
import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.db.MusicDatabase
import com.shiny.music.db.entities.SpeedDialItem
import com.shiny.music.extensions.toMediaItem
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.playback.ExoDownloadService
import com.shiny.music.playback.PlayerConnection
import com.shiny.music.playback.queues.YouTubeQueue
import com.shiny.music.search.SearchKind
import com.shiny.music.search.searchKind
import com.shiny.music.spotifyimport.SpotifyImportRepository
import com.shiny.music.spotifyimport.SpotifyTrackMeta
import com.shiny.music.ui.component.AnimatedBottomSheet
import com.shiny.music.ui.component.menuRowSurface
import com.shiny.music.ui.component.menuSurface
import com.shiny.music.ui.liquid.ExplicitBadge
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.PanelMargin
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.makeTimeString
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VersionPickerEntryPoint {
    fun spotifyImportRepository(): SpotifyImportRepository
}

private const val VERSION_LOOKUP_TIMEOUT_MS = 30_000L
private val versionRemoteSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseVersionSheet(
    isVisible: Boolean,
    currentId: String,
    title: String,
    artist: String,
    albumId: String? = null,
    albumName: String? = null,
    thumbnailUrl: String? = null,
    durationSec: Int = -1,
    explicit: Boolean = false,
    inLibrary: Boolean = false,
    currentAsSongItem: SongItem? = null,
    onSelect: (SongItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val liquid = Liquid.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val topGap = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 26.dp
    val bottomInset = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
    val libraryIdsList by database.librarySongIds().collectAsState(initial = emptyList())
    val libraryIds = remember(libraryIdsList) { libraryIdsList.toHashSet() }
    val coroutineScope = rememberCoroutineScope()

    var versions by remember { mutableStateOf<List<SongItem>>(emptyList()) }
    var continuations by remember { mutableStateOf<List<String>>(emptyList()) }
    var spotifyOrigin by remember { mutableStateOf<SpotifyTrackMeta?>(null) }
    var activeSpec by remember { mutableStateOf<VersionQuerySpec?>(null) }
    var effectiveRefDurationSec by remember { mutableIntStateOf(durationSec) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val fallbackCurrent = remember(
        currentId,
        title,
        artist,
        albumId,
        albumName,
        thumbnailUrl,
        durationSec,
        explicit,
        currentAsSongItem,
    ) {
        currentAsSongItem?.let { item ->
            val clean = sanitizeArtists(item.artists)
            if (clean.size != item.artists.size) item.copy(artists = clean) else item
        } ?: if (currentId.isNotBlank() && !currentId.startsWith("content://")) {
            val parsedArtists = splitArtistDisplayNames(artist)
                .map { Artist(name = it, id = null) }
            val validAlbum = albumId?.takeIf { it.isNotBlank() }?.let { id ->
                albumName?.takeIf { it.isNotBlank() }?.let { name -> Album(name = name, id = id) }
            }
            SongItem(
                id = currentId,
                title = title,
                artists = parsedArtists,
                album = validAlbum,
                duration = durationSec.takeIf { it > 0 },
                thumbnail = thumbnailUrl.orEmpty(),
                explicit = explicit,
            )
        } else {
            null
        }
    }

    val listState = rememberLazyListState()

    LaunchedEffect(isVisible, currentId, title, artist, reloadNonce) {
        if (!isVisible) return@LaunchedEffect
        loading = true
        loadingMore = false
        versions = emptyList()
        continuations = emptyList()
        spotifyOrigin = null
        activeSpec = null
        effectiveRefDurationSec = durationSec
        // Never call scrollToItem(0) before LazyColumn is mounted — scrollToItem suspends on
        // waitForFirstLayout and deadlocks while the loading spinner is shown instead of the list.
        listState.requestScrollToItem(0)

        var hasPartialResults = false

        try {
            val fetched = withTimeoutOrNull(VERSION_LOOKUP_TIMEOUT_MS) {
                val (origin, localOrigin) = withContext(Dispatchers.IO) {
                    val spOrigin = runCatching {
                        EntryPointAccessors
                            .fromApplication(context.applicationContext, VersionPickerEntryPoint::class.java)
                            .spotifyImportRepository()
                            .originForVideo(currentId)
                    }.getOrNull()
                    val vOrigin = if (spOrigin == null) {
                        runCatching {
                            VersionOriginStore.get(
                                context = context.applicationContext,
                                videoId = currentId,
                                currentTitle = title,
                            )
                        }.getOrNull()
                    } else {
                        null
                    }
                    spOrigin to vOrigin
                }
                spotifyOrigin = origin

                val spec = buildVersionQuerySpec(
                    title = title,
                    artist = artist,
                    albumName = albumName,
                    durationSec = durationSec,
                    spotifyOrigin = origin,
                    localOrigin = localOrigin,
                )
                activeSpec = spec

                withContext(Dispatchers.IO) {
                    fetchYouTubeVersions(
                        spec = spec,
                        currentItem = fallbackCurrent,
                        onPrimaryResults = { partial ->
                            withContext(Dispatchers.Main.immediate) {
                                if (!partial.failed && partial.items.any { it.id != currentId }) {
                                    hasPartialResults = true
                                    versions = partial.items
                                    effectiveRefDurationSec = partial.referenceDurationSec
                                }
                            }
                        },
                    )
                }
            }
            if (fetched != null && !fetched.failed) {
                versions = fetched.items.ifEmpty { listOfNotNull(fallbackCurrent) }
                continuations = fetched.continuations
                effectiveRefDurationSec = fetched.referenceDurationSec
            } else if (!hasPartialResults) {
                versions = emptyList()
                continuations = emptyList()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!hasPartialResults) {
                versions = emptyList()
                continuations = emptyList()
            }
        } finally {
            loading = false
        }
    }

    LaunchedEffect(isVisible, currentId, reloadNonce, loading) {
        if (!isVisible || loading) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val canScroll = listState.canScrollForward || listState.canScrollBackward
            Triple(lastVisible, canScroll, versions.size)
        }
            .distinctUntilChanged()
            .collect { (lastVisible, canScroll, total) ->
                val spec = activeSpec
                if (loadingMore || continuations.isEmpty() || total == 0 || spec == null) return@collect
                if (canScroll && lastVisible >= total - 4) {
                    loadingMore = true
                    val batch = withContext(Dispatchers.IO) {
                        fetchMoreYouTubeVersions(continuations, spec, currentId)
                    }
                    val existingIds = versions.mapTo(HashSet()) { it.id }
                    val added = batch.items.filter { it.id !in existingIds }
                    if (added.isNotEmpty()) {
                        versions = versions + added
                        continuations = batch.continuations
                    } else {
                        continuations = emptyList()
                    }
                    loadingMore = false
                }
            }
    }

    val subtitle = remember(title, artist, durationSec, spotifyOrigin) {
        val origin = spotifyOrigin
        if (origin != null) {
            val originDuration = (origin.durationMs / 1000L)
                .takeIf { it > 0 }
                ?.let { "${makeTimeString(it * 1000L)} on Spotify" }
            listOfNotNull(
                origin.title.trim().takeIf { it.isNotBlank() },
                origin.artist.trim().takeIf { it.isNotBlank() },
                originDuration,
            ).joinToString(" · ")
        } else {
            val cleanArtist = splitArtistDisplayNames(artist).joinToString(", ")
            listOfNotNull(
                title.trim().takeIf { it.isNotBlank() },
                cleanArtist.takeIf { it.isNotBlank() },
                durationSec.takeIf { it > 0 }?.let { makeTimeString(it * 1000L).takeIf { s -> s.isNotEmpty() } },
            ).joinToString(" · ")
        }
    }

    AnimatedBottomSheet(
        isVisible = isVisible,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = menuSurface(),
        contentColor = liquid.label,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        scrimColor = Color.Black.copy(alpha = 0.52f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 5.dp)
                        .background(liquid.label.copy(alpha = 0.22f), CircleShape)
                )
            }
        },
        contentWindowInsets = {
            BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        },
        modifier = Modifier
            .padding(top = topGap)
            .fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PanelMargin),
        ) {
            Text(
                text = stringResource(R.string.choose_a_version),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = liquid.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = liquid.label.copy(alpha = 0.58f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            when {
                loading && versions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = liquid.label,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = stringResource(R.string.version_finding),
                                fontSize = 13.sp,
                                color = liquid.label.copy(alpha = 0.58f),
                            )
                        }
                    }
                }

                versions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.version_none_found),
                                fontSize = 14.sp,
                                color = liquid.label.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(menuRowSurface())
                                    .clickable { reloadNonce++ }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.version_try_again),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = liquid.label,
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = bottomInset + 20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(
                            items = versions,
                            key = { it.id },
                        ) { item ->
                            val isCurrent = item.id == currentId
                            val isInLibrary = (isCurrent && inLibrary) || (item.id in libraryIds)
                            VersionOptionRow(
                                item = item,
                                isCurrent = isCurrent,
                                isInLibrary = isInLibrary,
                                referenceDurationSec = effectiveRefDurationSec,
                                onClick = {
                                    coroutineScope.launch {
                                        onSelect(item)
                                    }
                                },
                            )
                        }

                        if (loading || loadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = liquid.label.copy(alpha = 0.7f),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionOptionRow(
    item: SongItem,
    isCurrent: Boolean,
    isInLibrary: Boolean,
    referenceDurationSec: Int,
    onClick: () -> Unit,
) {
    val liquid = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val kindLabel = when (item.searchKind()) {
        SearchKind.MusicVideo -> stringResource(R.string.version_kind_music_video)
        SearchKind.Video -> stringResource(R.string.version_kind_upload)
        else -> stringResource(R.string.version_kind_song)
    }
    val artistText = item.artists
        .map { it.name.trim() }
        .filter { it.isNotBlank() && !isBogusArtistToken(it) }
        .joinToString(", ")
    val albumText = if (!item.isVideoSong) item.album?.name?.trim()?.takeIf { it.isNotBlank() } else null
    val secondaryText = listOfNotNull(
        artistText.takeIf { it.isNotBlank() },
        kindLabel,
        albumText,
    ).joinToString(" · ")

    val itemDuration = item.duration?.takeIf { it > 0 }
    val durationText = itemDuration?.let { makeTimeString(it * 1000L) }.orEmpty()
    val statusText = when {
        isInLibrary -> stringResource(R.string.version_in_your_library)
        isCurrent -> stringResource(R.string.version_current)
        referenceDurationSec > 0 && itemDuration != null -> {
            val diff = itemDuration - referenceDurationSec
            when {
                abs(diff) <= 5 -> stringResource(R.string.version_same_length)
                diff < 0 -> stringResource(R.string.version_shorter, formatDurationDelta(-diff))
                else -> stringResource(R.string.version_longer, formatDurationDelta(diff))
            }
        }
        else -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) menuRowSurface() else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnail.takeIf { it.isNotBlank() }?.resize(180, 180),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(menuRowSurface()),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = liquid.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.explicit) {
                    ExplicitBadge(modifier = Modifier.padding(start = 5.dp))
                }
            }
            if (secondaryText.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = secondaryText,
                    fontSize = 13.sp,
                    color = liquid.label.copy(alpha = 0.56f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (durationText.isNotEmpty() || statusText.isNotEmpty()) {
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (durationText.isNotEmpty()) {
                    Text(
                        text = durationText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = liquid.label.copy(alpha = 0.92f),
                        maxLines = 1,
                    )
                }
                if (statusText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusText,
                        fontSize = 12.sp,
                        color = liquid.label.copy(alpha = 0.54f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun formatDurationDelta(seconds: Int): String {
    if (seconds < 60) return "${seconds}s"
    val minutes = seconds / 60
    val rem = seconds % 60
    return if (rem == 0) "${minutes}m" else "${minutes}m ${rem}s"
}

private suspend fun fetchYouTubeVersions(
    spec: VersionQuerySpec,
    currentItem: SongItem?,
    onPrimaryResults: suspend (VersionFetchResult) -> Unit,
): VersionFetchResult = coroutineScope {
    if (spec.primaryQuery.isBlank() && spec.rawRefQuery.isBlank()) {
        return@coroutineScope VersionFetchResult(
            items = emptyList(),
            continuations = emptyList(),
            referenceDurationSec = spec.referenceDurationSec,
            failed = true,
        )
    }

    suspend fun runSearch(q: String, filter: YouTube.SearchFilter): com.music.innertube.pages.SearchResult? =
        YouTube.search(q, filter).getOrNull()

    suspend fun runSummary(q: String): com.music.innertube.pages.SearchSummaryPage? =
        YouTube.searchSummary(q).getOrNull()

    val songsPrimaryDeferred = async { runSearch(spec.primaryQuery, YouTube.SearchFilter.FILTER_SONG) }
    val videosPrimaryDeferred = async { runSearch(spec.primaryQuery, YouTube.SearchFilter.FILTER_VIDEO) }
    val summaryDeferred = async { runSummary(spec.primaryQuery) }

    val rawSongsDeferred = if (spec.rawRefQuery != spec.primaryQuery && spec.rawRefQuery.isNotBlank()) {
        async { runSearch(spec.rawRefQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val hintSongsDeferred = if (spec.hintQuery.isNotBlank() && spec.hintQuery != spec.primaryQuery) {
        async { runSearch(spec.hintQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val hintVideosDeferred = if (spec.hintQuery.isNotBlank() && spec.hintQuery != spec.primaryQuery) {
        async { runSearch(spec.hintQuery, YouTube.SearchFilter.FILTER_VIDEO) }
    } else {
        null
    }
    val currentSongsDeferred = if (spec.currentQuery.isNotBlank() && spec.currentQuery != spec.primaryQuery) {
        async { runSearch(spec.currentQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val altArtistSongsDeferred = spec.altArtistQueries.map { q ->
        async { runSearch(q, YouTube.SearchFilter.FILTER_SONG) }
    }
    val broadSongsDeferred = if (spec.shouldRunBroadUpfront) {
        async { runSearch(spec.broadTitleQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }

    var songsPrimary: com.music.innertube.pages.SearchResult? = null
    var videosPrimary: com.music.innertube.pages.SearchResult? = null
    var summary: com.music.innertube.pages.SearchSummaryPage? = null
    var songsPrimaryPending = true
    var videosPrimaryPending = true
    var summaryPending = true
    var emittedPartial = false

    while (songsPrimaryPending || videosPrimaryPending || summaryPending) {
        val completedSource = select<Int> {
            if (songsPrimaryPending) {
                songsPrimaryDeferred.onAwait {
                    songsPrimary = it
                    0
                }
            }
            if (videosPrimaryPending) {
                videosPrimaryDeferred.onAwait {
                    videosPrimary = it
                    1
                }
            }
            if (summaryPending) {
                summaryDeferred.onAwait {
                    summary = it
                    2
                }
            }
        }
        when (completedSource) {
            0 -> songsPrimaryPending = false
            1 -> videosPrimaryPending = false
            2 -> summaryPending = false
        }
        if (!emittedPartial && (songsPrimary != null || videosPrimary != null || summary != null)) {
            val partial = buildVersionFetchResult(
                spec = spec,
                currentItem = currentItem,
                songsPrimary = songsPrimary,
                videosPrimary = videosPrimary,
                summary = summary,
            )
            if (!partial.failed && partial.items.any { it.id != currentItem?.id }) {
                emittedPartial = true
                onPrimaryResults(partial)
            }
        }
    }

    val rawSongs = rawSongsDeferred?.await()
    val hintSongs = hintSongsDeferred?.await()
    val hintVideos = hintVideosDeferred?.await()
    val currentSongs = currentSongsDeferred?.await()
    val altArtistSongs = altArtistSongsDeferred.awaitAll().filterNotNull()
    var broadSongs = broadSongsDeferred?.await()

    val initialResult = buildVersionFetchResult(
        spec = spec,
        currentItem = currentItem,
        songsPrimary = songsPrimary,
        videosPrimary = videosPrimary,
        summary = summary,
        rawSongs = rawSongs,
        hintSongs = hintSongs,
        hintVideos = hintVideos,
        currentSongs = currentSongs,
        altArtistSongs = altArtistSongs,
        broadSongs = broadSongs,
        allowUnmatchedConsensusFallback = false,
    )

    // If scoped queries found no other versions (for example when the current item was credited to a
    // label/uploader channel and origin was unavailable), run a broad title search to recover singles.
    val otherVersionsCount = initialResult.items.count { it.id != currentItem?.id }
    val primaryMissedArtist = otherVersionsCount == 0 &&
        spec.broadTitleQuery.isNotBlank() &&
        (currentItem?.isVideoSong == true || spec.expectedArtists.isNotEmpty())
    if (!primaryMissedArtist) {
        return@coroutineScope initialResult
    }

    if (broadSongs == null && spec.broadTitleQuery != spec.primaryQuery) {
        broadSongs = runSearch(spec.broadTitleQuery, YouTube.SearchFilter.FILTER_SONG)
    }
    buildVersionFetchResult(
        spec = spec,
        currentItem = currentItem,
        songsPrimary = songsPrimary,
        videosPrimary = videosPrimary,
        summary = summary,
        rawSongs = rawSongs,
        hintSongs = hintSongs,
        hintVideos = hintVideos,
        currentSongs = currentSongs,
        altArtistSongs = altArtistSongs,
        broadSongs = broadSongs,
        allowUnmatchedConsensusFallback = true,
    )
}

private suspend fun fetchMoreYouTubeVersions(
    continuations: List<String>,
    spec: VersionQuerySpec,
    currentId: String,
): VersionFetchResult = coroutineScope {
    val results = continuations.take(2).map { token ->
        async { YouTube.searchContinuation(token).getOrNull() }
    }.awaitAll().filterNotNull()

    val filtered = results
        .flatMap { it.items }
        .filterIsInstance<SongItem>()
        .distinctBy { it.id }
        .filter { item ->
            item.isSameSongVersion(
                spec = spec,
                currentId = currentId,
                fromArtistScopedQuery = true,
            )
        }
        .mapIndexed { index, item ->
            item to scoreVersionCandidate(
                item = item,
                spec = spec,
                currentId = currentId,
                originalOrder = index,
            )
        }
        .sortedByDescending { it.second }
        .map { it.first }

    val remaining = continuations.drop(2) + results.mapNotNull { it.continuation }
    VersionFetchResult(
        items = filtered,
        continuations = remaining.distinct(),
        referenceDurationSec = spec.referenceDurationSec,
    )
}

suspend fun applyChosenSongVersion(
    context: Context,
    database: MusicDatabase,
    playerConnection: PlayerConnection?,
    oldSongId: String,
    isLocal: Boolean,
    picked: SongItem,
    forcePlay: Boolean,
    oldTitle: String = "",
    oldArtist: String = "",
    oldDurationSec: Int = -1,
) {
    val cleanPickedArtists = sanitizeArtists(picked.artists)
    val sanitizedPicked = if (cleanPickedArtists.size != picked.artists.size) {
        picked.copy(artists = cleanPickedArtists)
    } else {
        picked
    }
    val metadata = sanitizedPicked.toMediaMetadata()

    if (isLocal) {
        withContext(Dispatchers.IO) {
            database.insert(metadata)
            VersionOriginStore.recordSwitch(
                context = context.applicationContext,
                oldSongId = oldSongId,
                newSongId = sanitizedPicked.id,
                oldTitle = oldTitle,
                oldArtist = oldArtist,
                oldDurationSec = oldDurationSec,
                newTitle = sanitizedPicked.title,
            )
        }
        playerConnection?.playQueue(
            YouTubeQueue(
                endpoint = sanitizedPicked.endpoint ?: WatchEndpoint(videoId = sanitizedPicked.id),
                preloadItem = metadata,
            )
        )
        return
    }

    var shouldSyncRemote = false
    var wasLiked = false
    var wasInLibrary = false
    var remotePlaylistEdits: List<Triple<String, String, String>> = emptyList()

    withContext(Dispatchers.IO) {
        val existingOld = database.getSongById(oldSongId)
        val resolvedOldTitle = oldTitle.ifBlank { existingOld?.song?.title.orEmpty() }
        val resolvedOldArtist = oldArtist.ifBlank {
            existingOld?.artists?.joinToString(", ") { it.name }.orEmpty()
        }
        val resolvedOldDuration = if (oldDurationSec > 0) oldDurationSec else (existingOld?.song?.duration ?: -1)

        val wasDownloaded = existingOld?.song?.isDownloaded == true
        wasLiked = existingOld?.song?.liked == true
        wasInLibrary = existingOld?.song?.inLibrary != null
        shouldSyncRemote = oldSongId != sanitizedPicked.id && existingOld != null
        remotePlaylistEdits = if (oldSongId != sanitizedPicked.id) {
            database.playlistSongMaps(oldSongId).mapNotNull { map ->
                val setVideoId = map.setVideoId ?: return@mapNotNull null
                val browseId = database.getPlaylistByIdBlocking(map.playlistId)?.playlist?.browseId ?: return@mapNotNull null
                Triple(browseId, map.songId, setVideoId)
            }
        } else {
            emptyList()
        }

        if (existingOld != null) {
            database.replaceSongVersion(oldSongId, metadata)
        } else if (forcePlay) {
            database.insert(metadata)
        }

        val wasPinned = database.speedDialDao.isPinned(oldSongId).first()
        if (wasPinned && oldSongId != sanitizedPicked.id) {
            database.speedDialDao.delete(oldSongId)
            database.speedDialDao.insert(SpeedDialItem.fromYTItem(sanitizedPicked))
        }

        runCatching {
            VersionOriginStore.recordSwitch(
                context = context.applicationContext,
                oldSongId = oldSongId,
                newSongId = sanitizedPicked.id,
                oldTitle = resolvedOldTitle,
                oldArtist = resolvedOldArtist,
                oldDurationSec = resolvedOldDuration,
                newTitle = sanitizedPicked.title,
            )
        }

        runCatching {
            EntryPointAccessors
                .fromApplication(context.applicationContext, VersionPickerEntryPoint::class.java)
                .spotifyImportRepository()
                .remapMatchedVideo(oldSongId, sanitizedPicked.id)
        }

        if (wasDownloaded && oldSongId != sanitizedPicked.id) {
            DownloadService.sendRemoveDownload(
                context,
                ExoDownloadService::class.java,
                oldSongId,
                false,
            )
            val downloadRequest = DownloadRequest
                .Builder(sanitizedPicked.id, sanitizedPicked.id.toUri())
                .setCustomCacheKey(sanitizedPicked.id)
                .setData(sanitizedPicked.title.toByteArray())
                .build()
            DownloadService.sendAddDownload(
                context,
                ExoDownloadService::class.java,
                downloadRequest,
                false,
            )
        }
    }

    val mediaItem = sanitizedPicked.copy(thumbnail = sanitizedPicked.thumbnail.resize(1200, 1200)).toMediaItem()
    val replacedInQueue = playerConnection?.replaceQueueItem(
        oldId = oldSongId,
        newItem = mediaItem,
        playIfCurrent = forcePlay,
    ) == true
    if (!replacedInQueue && forcePlay) {
        playerConnection?.playQueue(
            YouTubeQueue(
                endpoint = sanitizedPicked.endpoint ?: WatchEndpoint(videoId = sanitizedPicked.id),
                preloadItem = metadata,
            )
        )
    }

    if (shouldSyncRemote) {
        versionRemoteSyncScope.launch {
            if (wasLiked) {
                runCatching { YouTube.likeVideo(sanitizedPicked.id, true) }
            }
            if (wasInLibrary) {
                if (sanitizedPicked.libraryAddToken != null) {
                    runCatching { YouTube.feedback(listOf(sanitizedPicked.libraryAddToken!!)) }
                } else {
                    runCatching { YouTube.toggleSongLibrary(sanitizedPicked.id, true) }
                }
            }
            remotePlaylistEdits.forEach { (browseId, oldId, setVideoId) ->
                runCatching {
                    YouTube.removeFromPlaylist(browseId, oldId, setVideoId)
                    YouTube.addToPlaylist(browseId, sanitizedPicked.id)
                }
            }
        }
    }
}
