package com.shiny.music.ui.liquid.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.shiny.music.constants.ListThumbnailSize
import com.shiny.music.constants.ThumbnailCornerRadius
import com.shiny.music.discover.AppleArtwork
import com.shiny.music.discover.ChartEntry
import com.shiny.music.discover.ChartKind
import com.shiny.music.discover.Resolution
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.PanelShape
import com.shiny.music.ui.liquid.SheetAtmosphereEffect
import com.shiny.music.ui.liquid.SkeletonBlock
import com.shiny.music.ui.liquid.TileShape
import com.shiny.music.ui.menu.YouTubeSongMenu
import com.shiny.music.viewmodels.DiscoverViewModel

internal fun LiquidActions.chartSongMenu(entry: ChartEntry, viewModel: DiscoverViewModel, kind: ChartKind = ChartKind.Songs) {
    floatingMenu { dismiss -> ChartSongMenu(entry, kind, viewModel, navController, dismiss) }
}

@Composable
private fun ChartSongMenu(
    entry: ChartEntry,
    kind: ChartKind,
    viewModel: DiscoverViewModel,
    navController: NavController,
    onDismiss: () -> Unit,
) {
    var song by remember(entry.id) { mutableStateOf(viewModel.knownSong(entry)) }
    LaunchedEffect(entry.id) {
        if (song != null) return@LaunchedEffect
        when (val found = viewModel.findSong(entry, kind)) {
            is Resolution.Found -> song = found.item
            else -> {
                onDismiss()
                viewModel.report(found, entry.title)
            }
        }
    }
    val ready = song
    if (ready != null) YouTubeSongMenu(song = ready, navController = navController, onDismiss = onDismiss)
    else ChartSongMenuWaiting(entry)
}

@Composable
private fun ChartSongMenuWaiting(entry: ChartEntry) {
    val cover = remember(entry.artwork) { AppleArtwork.square(entry.artwork, 200) }
    SheetAtmosphereEffect(cover)
    Column(Modifier.fillMaxWidth()) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(entry.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = {
                Artwork(model = cover, shape = RoundedCornerShape(ThumbnailCornerRadius), modifier = Modifier.size(ListThumbnailSize))
            },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(3) { SkeletonBlock(Modifier.weight(1f).height(84.dp), TileShape) }
        }
        repeat(3) { SkeletonBlock(Modifier.fillMaxWidth().padding(top = 12.dp).height(112.dp), PanelShape) }
    }
}
