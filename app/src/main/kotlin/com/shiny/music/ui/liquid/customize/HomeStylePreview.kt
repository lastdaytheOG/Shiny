package com.shiny.music.ui.liquid.customize

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalDatabase
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.constants.CombineDownloadsWithDeviceKey
import com.shiny.music.extensions.metadata
import com.shiny.music.models.MediaMetadata
import com.shiny.music.models.toMediaMetadata
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.home.*
import com.shiny.music.ui.liquid.screens.AccountAvatar
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.utils.resize
import com.shiny.music.utils.rememberPreference

@Composable
internal fun rememberHomePreviewTracks(): List<MediaMetadata> {
    val connection = LocalPlayerConnection.current
    val current = connection?.mediaMetadata?.collectAsState()?.value
    val queue = connection?.queueWindows?.collectAsState()?.value.orEmpty()
    val database = LocalDatabase.current
    val library by remember(database) { database.topSongs(8) }.collectAsState(initial = emptyList())
    val fallback = "android.resource://" + LocalContext.current.packageName + "/" + R.drawable.splash_artwork
    return remember(current, queue, library, fallback) {
        val tracks = buildList {
            current?.let { add(it) }
            addAll(queue.take(8).mapNotNull { it.mediaItem.metadata })
            addAll(library.map { it.toMediaMetadata() })
        }.distinctBy { it.id }.take(8)
        tracks.map { if (it.thumbnailUrl.isNullOrBlank()) it.copy(thumbnailUrl = fallback) else it }.ifEmpty {
            listOf(MediaMetadata("preview", "Shiny Music", emptyList(), 0, thumbnailUrl = fallback))
        }
    }
}

private fun MediaMetadata.artistLine() = artists.joinToString { it.name }

@Composable
internal fun HomeStylePreview(style: HomeStyle, tracks: List<MediaMetadata>, heroFraction: Float = HeroHeightFraction) {
    val changed by rememberPreference(HomeLayoutPrefs.changed(style), emptySet())
    val rawOrder by rememberPreference(HomeLayoutPrefs.order(style), "")
    val order = remember(style, rawOrder) { HomeLayoutPrefs.decodeOrder(rawOrder, style) }
    val sections = HomeLayoutPrefs.topOrder(order, style).filter { it.shownWith(changed, style) }
    val track = tracks.first()
    val colors = Liquid.colors
    val hero = style == HomeStyle.Hero
    BoxWithConstraints(Modifier.fillMaxSize().pageGround(colors.background)) {
        val heroHeight = maxHeight * heroFraction
        Column(Modifier.fillMaxSize().wrapContentHeight(align = Alignment.Top, unbounded = true)) {
            if (sections.firstOrNull() != HomePart.Top) Spacer(Modifier.height(statusBarHeight() + 40.dp))
            sections.take(3).forEachIndexed { index, part ->
                key(part) {
                    when (part) {
                        HomePart.Top -> if (hero) {
                            val label = stringResource(R.string.home_hero_continue)
                            val card = remember(track, label) {
                                HeroCard(
                                    key = track.id, label = label, labelCover = null, labelName = null, roundCover = false,
                                    title = homeTitle(track.title),
                                    byline = homeByline(track.artistLine()),
                                    art = track.thumbnailUrl?.resize(800, 800), mediaId = track.id, play = {},
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(heroHeight).then(if (colors.scene != null) Modifier else Modifier.hideSeam(colors.background))) {
                                HeroArtSlide(card, playing = false, motionAllowed = false, onPlay = {})
                            }
                        } else {
                            CompactTop(track.thumbnailUrl, minimal = style == HomeStyle.HopIn) {
                                HomeSectionTitle(style.title, topHeading = true)
                                if (style == HomeStyle.ListenNow) PreviewTrackGrid(tracks)
                                else PreviewShortcuts(order.filter { it.shownWith(changed, style) }, tracks)
                            }
                        }
                        HomePart.MostPlayed, HomePart.History -> {
                            HomeSectionTitle(part.label(style), onClick = {})
                            PreviewTrackGrid(tracks, ranked = part == HomePart.MostPlayed)
                        }
                        else -> {
                            HomeSectionTitle(part.label(style), onClick = {})
                            Row(Modifier.padding(start = HomeInset).wrapContentWidth(align = Alignment.Start, unbounded = true), horizontalArrangement = Arrangement.spacedBy(HomeGap)) {
                                repeat(minOf(3, tracks.size)) { i ->
                                    val song = tracks[(i + index.coerceAtLeast(1) - 1) % tracks.size]
                                    HomeCard(
                                        title = song.title, subtitle = song.artistLine(),
                                        artwork = song.thumbnailUrl?.resize(360, 360), onClick = {},
                                        width = when (part) {
                                            HomePart.LikedSongs, HomePart.RecentlyAdded, HomePart.OnDevice, HomePart.Downloads -> LibraryCoverSize
                                            HomePart.RecentlyPlayed, HomePart.DontForget -> RecentlyPlayedCoverSize
                                            HomePart.Playlists, HomePart.NewFromArtists -> PlaylistCoverSize
                                            HomePart.Picks -> 184.dp
                                            else -> HomeCardSize
                                        },
                                        circular = part == HomePart.Artists,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = statusBarHeight() + 14.dp, start = (if (style == HomeStyle.Hero) HomeHeroInset else HomeInset) - 8.dp, end = if (style == HomeStyle.Hero) 30.dp else HomeInset),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_launcher_nobg), null, tint = if (style == HomeStyle.Hero) Color.White else colors.label,
                modifier = Modifier.size(34.dp))
            AccountAvatar(null) {}
        }
    }
}

@Composable
private fun PreviewTrackGrid(tracks: List<MediaMetadata>, ranked: Boolean = false) {
    HomeTrackGrid(tracks, key = { it.id }) { song, index, modifier ->
        HomeTrackRow(
            songId = null, title = song.title, subtitle = song.artistLine(), artwork = song.thumbnailUrl?.resize(180, 180),
            isActive = false, onClick = {}, onLongClick = {}, modifier = modifier, rank = if (ranked) index + 1 else null,
        )
    }
}

@Composable
private fun PreviewShortcuts(order: List<HomePart>, tracks: List<MediaMetadata>) {
    val combine by rememberPreference(CombineDownloadsWithDeviceKey, false)
    val parts = order.filter { it.parentFor(HomeStyle.HopIn) == HomePart.Top || it == HomePart.History }
        .map { if (combine && it == HomePart.Downloads) HomePart.OnDevice else it }.distinct()
    ShortcutGrid(parts) { part, modifier ->
        val icon = when (part) {
            HomePart.LikedSongs -> Icons.Rounded.Favorite
            HomePart.Downloads -> Icons.Rounded.DownloadDone
            HomePart.OnDevice -> Icons.Rounded.PhoneAndroid
            HomePart.RecentlyAdded -> Icons.Rounded.LibraryAdd
            else -> Icons.Rounded.History
        }
        val cover = when (part) {
            HomePart.History -> tracks.first().thumbnailUrl
            HomePart.RecentlyAdded -> tracks.last().thumbnailUrl
            else -> null
        }
        ShortcutCell(part.label(HomeStyle.HopIn), cover, icon, {}, modifier,
            plate = if (part == HomePart.LikedSongs) Liquid.colors.accent else null)
    }
}

private fun Modifier.hideSeam(color: androidx.compose.ui.graphics.Color): Modifier = drawWithContent {
    drawContent()
    val edge = 3.dp.toPx()
    drawRect(color, androidx.compose.ui.geometry.Offset(0f, size.height - edge), androidx.compose.ui.geometry.Size(size.width, edge * 1.5f))
}
