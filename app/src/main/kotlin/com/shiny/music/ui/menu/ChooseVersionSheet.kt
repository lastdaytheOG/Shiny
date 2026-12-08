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
import com.shiny.music.search.SearchText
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VersionPickerEntryPoint {
    fun spotifyImportRepository(): SpotifyImportRepository
}

private data class VersionFetchResult(
    val items: List<SongItem>,
    val continuations: List<String>,
    val referenceDurationSec: Int,
    val failed: Boolean = false,
)

private const val VERSION_LOOKUP_TIMEOUT_MS = 30_000L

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
        currentAsSongItem ?: if (currentId.isNotBlank() && !currentId.startsWith("content://")) {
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
        effectiveRefDurationSec = durationSec

        try {
            listState.scrollToItem(0)
            val origin = withContext(Dispatchers.IO) {
                runCatching {
                    EntryPointAccessors
                        .fromApplication(context.applicationContext, VersionPickerEntryPoint::class.java)
                        .spotifyImportRepository()
                        .originForVideo(currentId)
                }.getOrNull()
            }
            spotifyOrigin = origin

            val fetched = withTimeoutOrNull(VERSION_LOOKUP_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    fetchYouTubeVersions(
                        title = title,
                        artist = artist,
                        durationSec = durationSec,
                        origin = origin,
                        currentItem = fallbackCurrent,
                    )
                }
            }
            if (fetched != null) {
                versions = fetched.items
                continuations = fetched.continuations
                effectiveRefDurationSec = fetched.referenceDurationSec
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            versions = emptyList()
            continuations = emptyList()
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
                if (loadingMore || continuations.isEmpty() || total == 0) return@collect
                if (canScroll && lastVisible >= total - 4) {
                    loadingMore = true
                    val batch = withContext(Dispatchers.IO) {
                        fetchMoreYouTubeVersions(continuations, effectiveRefDurationSec)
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
                loading -> {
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

                        if (loadingMore) {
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

private val BRACKET_TAG_REGEX = Regex("""\s*([(\[][^)\]]*[)\]])""")
private val BRACKET_CAPTURE_REGEX = Regex("""[({\[]\s*([^)\]}]+?)\s*[)}\]]""")
private val FEAT_SUFFIX_REGEX = Regex("""\s+\b(?:feat|ft|featuring)\b.*$""", RegexOption.IGNORE_CASE)
private val VERSION_DASH_REGEX = Regex("""\s+-\s+(?:remaster(?:ed)?|live|acoustic|radio\s+edit|single\s+version|original\s+mix|mono|stereo|deluxe|bonus\s+track|from\s+["“].*)$""", RegexOption.IGNORE_CASE)
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|·|\bfeat\.?\b|\bft\.?\b)\s*""", RegexOption.IGNORE_CASE)
private val VIEW_COUNT_REGEX = Regex("""^\d+(?:[.,]\d+)?\s*[KMBkmb]?\s+views?$""", RegexOption.IGNORE_CASE)
private val CLOCK_REGEX = Regex("""^\d+(?::\d{2}){1,2}$""")
private val COVER_HINT_WORDS = setOf("cover", "violin", "piano", "cello", "guitar", "flute", "saxophone", "karaoke", "instrumental", "tribute", "remix", "version", "slowed", "reverb", "sped", "acoustic", "live")
private val BRACKET_NOISE_WORDS = setOf("official", "video", "audio", "lyrics", "lyric", "visualizer", "mv", "hd", "4k", "explicit", "clean", "remaster", "remastered", "feat", "ft", "featuring", "with", "full", "song")

private fun splitArtistDisplayNames(raw: String): List<String> =
    raw.split(ARTIST_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }

private fun isBogusArtistToken(token: String): Boolean =
    VIEW_COUNT_REGEX.matches(token) || CLOCK_REGEX.matches(token) || token.equals("<unknown>", ignoreCase = true)

private fun stripVersionTitle(raw: String): String =
    raw.trim()
        .replace(BRACKET_TAG_REGEX, " ")
        .replace(FEAT_SUFFIX_REGEX, "")
        .replace(VERSION_DASH_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
        .ifBlank { raw.trim() }

private fun extractBracketHintArtist(rawTitle: String, currentArtist: String): String {
    val currentCanon = SearchText.canonical(currentArtist)
    val hints = BRACKET_CAPTURE_REGEX.findAll(rawTitle)
        .map { it.groupValues[1].trim() }
        .mapNotNull { inside ->
            val words = inside.split(MULTI_SPACE_REGEX)
                .filter { w ->
                    val low = w.lowercase().replace(Regex("""[^a-z0-9]"""), "")
                    low.isNotEmpty() && low !in BRACKET_NOISE_WORDS && low !in COVER_HINT_WORDS
                }
            words.joinToString(" ").takeIf { it.isNotBlank() }
        }
        .filter { SearchText.canonical(it) != currentCanon }
        .toList()
    return hints.firstOrNull().orEmpty()
}

private fun SongItem.isReasonableVersionDuration(referenceSec: Int): Boolean {
    val d = duration ?: return true
    if (d <= 0) return true
    val maxAllowed = if (referenceSec > 0) maxOf(referenceSec * 4, 1800) else 1800
    val minAllowed = if (referenceSec > 30) 15 else 1
    return d in minAllowed..maxAllowed
}

private fun SongItem.mergeRicher(other: SongItem): SongItem {
    val mergedArtists = if (artists.any { !isBogusArtistToken(it.name) }) artists else other.artists
    return copy(
        artists = mergedArtists.ifEmpty { other.artists },
        album = album ?: other.album,
        duration = duration ?: other.duration,
        musicVideoType = musicVideoType ?: other.musicVideoType,
        thumbnail = thumbnail.ifBlank { other.thumbnail },
        explicit = explicit || other.explicit,
        libraryAddToken = libraryAddToken ?: other.libraryAddToken,
        libraryRemoveToken = libraryRemoveToken ?: other.libraryRemoveToken,
    )
}

private fun scoreVersionCandidate(
    item: SongItem,
    targetBaseTitle: String,
    targetArtist: String,
    secondaryArtist: String,
    referenceDurationSec: Int,
    currentId: String,
    originalOrder: Int,
): Double {
    val targetTitleCanon = SearchText.canonical(targetBaseTitle)
    val targetTitleTokens = SearchText.tokens(targetTitleCanon).filter { it !in SearchText.STOP && it !in SearchText.NOISE }
    val itemTitleCanon = SearchText.canonical(item.title)
    val itemCoreCanon = SearchText.canonical(stripVersionTitle(item.title))
    val itemTitleTokens = SearchText.tokens(itemTitleCanon).toSet()

    val titleScore = when {
        targetTitleCanon.isNotEmpty() && itemCoreCanon == targetTitleCanon -> 42.0
        targetTitleCanon.isNotEmpty() && itemTitleCanon.contains(targetTitleCanon) -> 34.0
        targetTitleTokens.isNotEmpty() -> {
            val hits = targetTitleTokens.count { it in itemTitleTokens }.toDouble() / targetTitleTokens.size
            if (hits >= 0.5) 28.0 * hits else -24.0
        }
        else -> 0.0
    }

    val artistCanon = SearchText.canonical(targetArtist)
    val secondaryCanon = SearchText.canonical(secondaryArtist)
    val itemArtistsCanon = item.artists
        .map { SearchText.canonical(it.name.replace("VEVO", "", ignoreCase = true).replace(" - Topic", "", ignoreCase = true)) }
        .filter { it.isNotBlank() }

    fun matchesArtistInList(target: String): Boolean {
        if (target.isBlank()) return false
        val targetWords = SearchText.tokens(target).filter { it.length >= 2 }
        return itemArtistsCanon.any { cand ->
            cand == target || cand.contains(target) || target.contains(cand) ||
                (targetWords.isNotEmpty() && targetWords.all { it in cand })
        }
    }

    val artistScore = when {
        matchesArtistInList(artistCanon) -> 36.0
        artistCanon.isNotBlank() && itemTitleCanon.contains(artistCanon) -> 28.0
        matchesArtistInList(secondaryCanon) -> 16.0
        secondaryCanon.isNotBlank() && itemTitleCanon.contains(secondaryCanon) -> 12.0
        else -> 0.0
    }

    val durationScore = if (referenceDurationSec > 0 && item.duration != null && item.duration!! > 0) {
        val diff = abs(item.duration!! - referenceDurationSec)
        when {
            diff <= 5 -> 16.0
            diff <= 15 -> 10.0
            diff <= 30 -> 4.0
            else -> 0.0
        }
    } else {
        0.0
    }

    val kindScore = when (item.searchKind()) {
        SearchKind.Song -> 8.0
        SearchKind.MusicVideo -> 5.0
        SearchKind.Video -> 3.0
        else -> 0.0
    }

    val currentBonus = if (item.id == currentId && titleScore >= 0.0) 6.0 else 0.0
    val orderTieBreak = -originalOrder * 0.02
    return titleScore + artistScore + durationScore + kindScore + currentBonus + orderTieBreak
}

private suspend fun fetchYouTubeVersions(
    title: String,
    artist: String,
    durationSec: Int,
    origin: SpotifyTrackMeta?,
    currentItem: SongItem?,
): VersionFetchResult = coroutineScope {
    val rawTitle = title.trim()
    val currentArtistsList = splitArtistDisplayNames(artist)
    val currentPrimaryArtist = currentArtistsList.firstOrNull().orEmpty()

    val refTitle = origin?.title?.takeIf { it.isNotBlank() } ?: rawTitle
    val refArtistRaw = origin?.artist?.takeIf { it.isNotBlank() } ?: artist
    val refArtistsList = splitArtistDisplayNames(refArtistRaw)
    val refPrimaryArtist = refArtistsList.firstOrNull().orEmpty()
    val refDurationSec = (origin?.durationMs?.div(1000))?.takeIf { it > 0 } ?: durationSec

    val baseRefTitle = stripVersionTitle(refTitle)
    val bracketHint = extractBracketHintArtist(rawTitle, currentPrimaryArtist)
    val primaryQuery = listOf(baseRefTitle, refPrimaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    val rawRefQuery = listOf(refTitle, refPrimaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    val hintQuery = if (bracketHint.isNotBlank()) "$baseRefTitle $bracketHint".trim() else ""
    val currentQuery = if (origin != null) {
        listOf(stripVersionTitle(rawTitle), currentPrimaryArtist).filter { it.isNotBlank() }.joinToString(" ").trim()
    } else {
        ""
    }
    val lookslikeCoverOrAlt = COVER_HINT_WORDS.any { rawTitle.contains(it, ignoreCase = true) }
    val shouldRunBroadTitle = baseRefTitle.isNotBlank() &&
        baseRefTitle != primaryQuery &&
        hintQuery.isBlank() &&
        (lookslikeCoverOrAlt || (baseRefTitle.contains(" ") && baseRefTitle.length >= 12))

    if (primaryQuery.isBlank() && rawRefQuery.isBlank()) {
        return@coroutineScope VersionFetchResult(
            items = emptyList(),
            continuations = emptyList(),
            referenceDurationSec = refDurationSec,
            failed = true,
        )
    }

    var anySucceeded = false
    suspend fun runSearch(q: String, filter: YouTube.SearchFilter): com.music.innertube.pages.SearchResult? =
        YouTube.search(q, filter)
            .onSuccess { anySucceeded = true }
            .getOrNull()

    suspend fun runSummary(q: String): com.music.innertube.pages.SearchSummaryPage? =
        YouTube.searchSummary(q)
            .onSuccess { anySucceeded = true }
            .getOrNull()

    val songsPrimaryDeferred = async { runSearch(primaryQuery, YouTube.SearchFilter.FILTER_SONG) }
    val videosPrimaryDeferred = async { runSearch(primaryQuery, YouTube.SearchFilter.FILTER_VIDEO) }
    val summaryDeferred = async { runSummary(primaryQuery) }

    val rawSongsDeferred = if (rawRefQuery != primaryQuery && rawRefQuery.isNotBlank()) {
        async { runSearch(rawRefQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val hintSongsDeferred = if (hintQuery.isNotBlank() && hintQuery != primaryQuery) {
        async { runSearch(hintQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val hintVideosDeferred = if (hintQuery.isNotBlank() && hintQuery != primaryQuery) {
        async { runSearch(hintQuery, YouTube.SearchFilter.FILTER_VIDEO) }
    } else {
        null
    }
    val currentSongsDeferred = if (currentQuery.isNotBlank() && currentQuery != primaryQuery) {
        async { runSearch(currentQuery, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }
    val broadSongsDeferred = if (shouldRunBroadTitle) {
        async { runSearch(baseRefTitle, YouTube.SearchFilter.FILTER_SONG) }
    } else {
        null
    }

    val songsPrimary = songsPrimaryDeferred.await()
    val videosPrimary = videosPrimaryDeferred.await()
    val summary = summaryDeferred.await()
    val rawSongs = rawSongsDeferred?.await()
    val hintSongs = hintSongsDeferred?.await()
    val hintVideos = hintVideosDeferred?.await()
    val currentSongs = currentSongsDeferred?.await()
    val broadSongs = broadSongsDeferred?.await()

    if (!anySucceeded) {
        return@coroutineScope VersionFetchResult(
            items = emptyList(),
            continuations = emptyList(),
            referenceDurationSec = refDurationSec,
            failed = true,
        )
    }

    val byId = LinkedHashMap<String, SongItem>()
    fun collectCandidate(candidate: SongItem) {
        if (candidate.searchKind() == SearchKind.Unsupported) return
        if (!candidate.isReasonableVersionDuration(refDurationSec)) return
        val prev = byId[candidate.id]
        byId[candidate.id] = prev?.mergeRicher(candidate) ?: candidate
    }

    summary?.summaries.orEmpty().flatMap { it.items }.filterIsInstance<SongItem>().forEach(::collectCandidate)
    val songsList = songsPrimary?.items.orEmpty().filterIsInstance<SongItem>()
    val videosList = videosPrimary?.items.orEmpty().filterIsInstance<SongItem>()
    val maxPrimary = maxOf(songsList.size, videosList.size)
    for (i in 0 until maxPrimary) {
        songsList.getOrNull(i)?.let(::collectCandidate)
        videosList.getOrNull(i)?.let(::collectCandidate)
    }
    rawSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach(::collectCandidate)
    hintSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach(::collectCandidate)
    hintVideos?.items.orEmpty().filterIsInstance<SongItem>().forEach(::collectCandidate)
    currentSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach(::collectCandidate)
    broadSongs?.items.orEmpty().filterIsInstance<SongItem>().forEach(::collectCandidate)

    if (currentItem != null) {
        val prev = byId[currentItem.id]
        if (prev == null) {
            byId[currentItem.id] = currentItem
        } else {
            byId[currentItem.id] = prev.mergeRicher(currentItem)
        }
    }

    val effectiveArtistForScoring = if (bracketHint.isNotBlank() && origin == null) bracketHint else refPrimaryArtist
    val secondaryArtistForScoring = if (bracketHint.isNotBlank() && origin == null) currentPrimaryArtist else currentPrimaryArtist

    val sorted = byId.values.mapIndexed { index, item ->
        item to scoreVersionCandidate(
            item = item,
            targetBaseTitle = baseRefTitle,
            targetArtist = effectiveArtistForScoring,
            secondaryArtist = secondaryArtistForScoring,
            referenceDurationSec = refDurationSec,
            currentId = currentItem?.id.orEmpty(),
            originalOrder = index,
        )
    }.sortedByDescending { it.second }.map { it.first }

    val nextContinuations = listOfNotNull(
        songsPrimary?.continuation,
        videosPrimary?.continuation,
        hintSongs?.continuation,
        hintVideos?.continuation,
    ).distinct()

    VersionFetchResult(
        items = sorted,
        continuations = nextContinuations,
        referenceDurationSec = refDurationSec,
        failed = false,
    )
}

private suspend fun fetchMoreYouTubeVersions(
    continuations: List<String>,
    durationSec: Int,
): VersionFetchResult = coroutineScope {
    val results = continuations.take(2).map { token ->
        async { YouTube.searchContinuation(token).getOrNull() }
    }.awaitAll().filterNotNull()

    val items = results
        .flatMap { it.items }
        .filterIsInstance<SongItem>()
        .filter { it.searchKind() != SearchKind.Unsupported && it.isReasonableVersionDuration(durationSec) }
        .distinctBy { it.id }

    val remaining = continuations.drop(2) + results.mapNotNull { it.continuation }
    VersionFetchResult(
        items = items,
        continuations = remaining.distinct(),
        referenceDurationSec = durationSec,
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
) {
    val metadata = picked.toMediaMetadata()
    if (isLocal) {
        withContext(Dispatchers.IO) {
            database.insert(metadata)
        }
        playerConnection?.playQueue(
            YouTubeQueue(
                endpoint = picked.endpoint ?: WatchEndpoint(videoId = picked.id),
                preloadItem = metadata,
            )
        )
        return
    }

    withContext(Dispatchers.IO) {
        val existingOld = database.getSongById(oldSongId)
        val wasDownloaded = existingOld?.song?.isDownloaded == true
        val wasLiked = existingOld?.song?.liked == true
        val wasInLibrary = existingOld?.song?.inLibrary != null
        val remotePlaylistEdits = if (oldSongId != picked.id) {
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
        if (wasPinned && oldSongId != picked.id) {
            database.speedDialDao.delete(oldSongId)
            database.speedDialDao.insert(SpeedDialItem.fromYTItem(picked))
        }

        runCatching {
            EntryPointAccessors
                .fromApplication(context.applicationContext, VersionPickerEntryPoint::class.java)
                .spotifyImportRepository()
                .remapMatchedVideo(oldSongId, picked.id)
        }

        if (oldSongId != picked.id && existingOld != null) {
            if (wasLiked) {
                runCatching { YouTube.likeVideo(picked.id, true) }
            }
            if (wasInLibrary) {
                if (picked.libraryAddToken != null) {
                    runCatching { YouTube.feedback(listOf(picked.libraryAddToken!!)) }
                } else {
                    runCatching { YouTube.toggleSongLibrary(picked.id, true) }
                }
            }
            remotePlaylistEdits.forEach { (browseId, oldId, setVideoId) ->
                runCatching {
                    YouTube.removeFromPlaylist(browseId, oldId, setVideoId)
                    YouTube.addToPlaylist(browseId, picked.id)
                }
            }
        }

        if (wasDownloaded && oldSongId != picked.id) {
            DownloadService.sendRemoveDownload(
                context,
                ExoDownloadService::class.java,
                oldSongId,
                false,
            )
            val downloadRequest = DownloadRequest
                .Builder(picked.id, picked.id.toUri())
                .setCustomCacheKey(picked.id)
                .setData(picked.title.toByteArray())
                .build()
            DownloadService.sendAddDownload(
                context,
                ExoDownloadService::class.java,
                downloadRequest,
                false,
            )
        }
    }

    val mediaItem = picked.copy(thumbnail = picked.thumbnail.resize(1200, 1200)).toMediaItem()
    val replacedInQueue = playerConnection?.replaceQueueItem(
        oldId = oldSongId,
        newItem = mediaItem,
        playIfCurrent = forcePlay,
    ) == true
    if (!replacedInQueue && forcePlay) {
        playerConnection?.playQueue(
            YouTubeQueue(
                endpoint = picked.endpoint ?: WatchEndpoint(videoId = picked.id),
                preloadItem = metadata,
            )
        )
    }
}
