package com.shiny.music.ui.liquid.screens

import android.os.Build
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.SongItem
import com.shiny.music.R
import com.shiny.music.home.ArtistVideos
import com.shiny.music.home.SimilarPicks
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.home.HomeInset
import com.shiny.music.ui.liquid.home.HomeLabelStyle
import com.shiny.music.ui.liquid.home.HomeRowHeight
import com.shiny.music.ui.liquid.home.HomeTrackRow
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.rememberLiquidActions
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val SmallLine = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, letterSpacing = (-0.06).em)
private val BigLine = TextStyle(fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-0.07).em)

// "similar to <artist>": shows featured songs only below the artist header.
@Composable
fun LiquidArtistSimilarScreen(navController: NavController, artistId: String) {
    val actions = rememberLiquidActions(navController) ?: return
    val media by actions.playerConnection.mediaMetadata.collectAsState()
    val picks = remember(artistId) { SimilarPicks.get(artistId) }
    var name by remember(artistId) { mutableStateOf(picks?.artistName.orEmpty()) }
    var photo by remember(artistId) { mutableStateOf(picks?.artistPhoto) }
    var songs by remember(artistId) {
        mutableStateOf(picks?.items?.filterIsInstance<SongItem>().orEmpty())
    }
    var deepLoading by remember(artistId) { mutableStateOf(true) }

    LaunchedEffect(artistId) {
        val picked = picks?.items.orEmpty()
        val pickedArtists = picked.filterIsInstance<ArtistItem>()
        val pickedSongs = picked.filterIsInstance<SongItem>()
        val page = withContext(Dispatchers.IO) { YouTube.artist(artistId).getOrNull() }
        if (page == null) {
            deepLoading = false
            return@LaunchedEffect
        }
        name = page.artist.title
        photo = page.artist.thumbnail ?: photo
        val artists = (pickedArtists + page.sections.filter { it.items.firstOrNull() is ArtistItem }.flatMap { it.items.filterIsInstance<ArtistItem>() }).distinctBy { it.id }
        // a handful of the similar artists' pages at once; slow or failing ones are left out
        val pages = withContext(Dispatchers.IO) {
            coroutineScope { artists.take(5).map { a -> async { withTimeoutOrNull(8_000) { YouTube.artist(a.id).getOrNull() } } }.awaitAll() }
        }.filterNotNull()
        // the box's own songs first, then three top songs from each, one artist at a time
        songs = (pickedSongs + ArtistVideos.interleave(
            pages.map { p -> p.sections.firstOrNull { (it.items.firstOrNull() as? SongItem)?.album != null }?.items?.filterIsInstance<SongItem>()?.take(3).orEmpty() },
            15,
        )).distinctBy { it.id }
        deepLoading = false
    }

    val band = photo?.resize(544, 544)
    val raw = com.shiny.music.ui.liquid.rememberArtworkTones(
        band?.resize(120, 120), com.shiny.music.ui.liquid.NeutralTones,
    )
    val palette = com.shiny.music.ui.liquid.rememberArtworkPalette(raw)
    val background = when {
        Liquid.colors.themed -> palette.tones.deep
        band == null -> Liquid.colors.background
        else -> androidx.compose.ui.graphics.lerp(palette.tones.deep, Color.Black, 0.35f)
    }
    val seam = if (Liquid.colors.themed) palette.tones.edge.copy(alpha = 0.80f) else background.copy(alpha = 0.72f)
    val bandHeight = LocalConfiguration.current.screenHeightDp.dp * 0.42f

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(background) },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenWidth = maxWidth
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = liquidBottomPadding())) {
                item(key = "band") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(bandHeight),
                    ) {
                        if (photo != null) {
                            // a small copy softened, so it reads as colour and light rather than a photo
                            AsyncImage(
                                model = photo?.resize(96, 96),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(10.dp) else Modifier),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val h = size.height
                                    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.32f), 1f to Color.Transparent, endY = h * 0.35f))
                                    drawRect(
                                        Brush.verticalGradient(0f to Color.Transparent, 0.6f to seam, 1f to background, startY = h * 0.38f, endY = h),
                                        topLeft = Offset(0f, h * 0.38f),
                                    )
                                },
                        )
                        Column(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = HomeInset - 3.dp, end = HomeInset, bottom = 14.dp),
                        ) {
                            Text(stringResource(R.string.similar_small_line), style = SmallLine, color = palette.title, maxLines = 1)
                            Text(name, style = BigLine, color = palette.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (songs.isNotEmpty()) {
                    item(key = "songs_title") { SimilarTitle(stringResource(R.string.similar_songs), palette.metadata, top = 22.dp) }
                    item(key = "songs") {
                        val rows = minOf(3, songs.size).coerceAtLeast(1)
                        val state = rememberLazyGridState()
                        val column = if (screenWidth * 0.475f >= 320.dp) screenWidth * 0.475f else screenWidth * 0.76f
                        LazyHorizontalGrid(
                            rows = GridCells.Fixed(rows),
                            state = state,
                            flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
                            contentPadding = PaddingValues(horizontal = HomeInset),
                            horizontalArrangement = Arrangement.spacedBy(39.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HomeRowHeight * rows + 6.dp * (rows - 1)),
                        ) {
                            items(songs.size, key = { songs[it].id }) { i ->
                                val s = songs[i]
                                HomeTrackRow(
                                    palette = palette,
                                    songId = s.id,
                                    title = s.title,
                                    subtitle = s.artists.joinToString { it.name },
                                    artwork = s.thumbnail.resize(240, 240),
                                    isActive = s.id == media?.id,
                                    onClick = { if (s.id == media?.id) actions.togglePlayPause() else actions.open(s) },
                                    onLongClick = { actions.menu(s) },
                                    modifier = Modifier.width(column),
                                )
                            }
                        }
                    }
                }
                if (!deepLoading && songs.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.similar_empty),
                            fontSize = 13.sp,
                            color = palette.metadata,
                            modifier = Modifier.padding(horizontal = HomeInset, vertical = 28.dp),
                        )
                    }
                }
                item(key = "bottom") { Spacer(Modifier.height(50.dp)) }
            }
        }
        LiquidBackButton(
            onClick = { navController.navigateUp() },
            modifier = Modifier.padding(start = 16.dp, top = statusBarHeight() + 8.dp),
        )
    }
}

@Composable
private fun SimilarTitle(text: String, ink: Color, top: Dp = 30.dp) {
    Text(
        text,
        style = HomeLabelStyle,
        color = ink,
        maxLines = 1,
        modifier = Modifier.padding(start = HomeInset, end = HomeInset, top = top, bottom = 9.dp),
    )
}
