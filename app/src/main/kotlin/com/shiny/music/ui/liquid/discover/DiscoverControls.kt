package com.shiny.music.ui.liquid.discover

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.R
import com.shiny.music.discover.ChartRegion
import com.shiny.music.discover.ChartRegions
import com.shiny.music.home.HomeCharts
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SkeletonBlock
import com.shiny.music.ui.liquid.artworkRadius
import kotlinx.coroutines.launch

internal enum class DiscoverChartSelection {
    Songs,
    Artists,
    Albums,
}

@Composable
internal fun DiscoverChartLoading(selection: DiscoverChartSelection) {
    when (selection) {
        DiscoverChartSelection.Songs -> Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            repeat(3) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ChartRowHeight)
                        .padding(horizontal = PageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBlock(Modifier.size(width = 26.dp, height = 16.dp), RoundedCornerShape(4.dp))
                    Spacer(Modifier.width(10.dp))
                    SkeletonBlock(Modifier.size(ChartArtwork), RoundedCornerShape(8.dp))
                    Spacer(Modifier.width(13.dp))
                    Column {
                        SkeletonBlock(Modifier.size(width = 168.dp, height = 14.dp), RoundedCornerShape(4.dp))
                        Spacer(Modifier.height(6.dp))
                        SkeletonBlock(Modifier.size(width = 108.dp, height = 12.dp), RoundedCornerShape(4.dp))
                    }
                }
            }
        }

        DiscoverChartSelection.Artists -> Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(3) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    SkeletonBlock(Modifier.fillMaxWidth().widthIn(max = 96.dp).aspectRatio(1f), CircleShape)
                    Spacer(Modifier.height(10.dp))
                    SkeletonBlock(Modifier.width(76.dp).height(13.dp), RoundedCornerShape(4.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBlock(Modifier.width(54.dp).height(11.dp), RoundedCornerShape(4.dp))
                }
            }
        }

        DiscoverChartSelection.Albums -> Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(2) {
                Column(Modifier.weight(1f)) {
                    SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(10.dp))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBlock(Modifier.width(118.dp).height(14.dp), RoundedCornerShape(4.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBlock(Modifier.width(84.dp).height(12.dp), RoundedCornerShape(4.dp))
                }
            }
        }
    }
}

@Composable
internal fun DiscoverChartControls(
    region: ChartRegion?,
    selection: DiscoverChartSelection,
    reduceMotion: Boolean,
    onSelectionChange: (DiscoverChartSelection) -> Unit,
    onRegionClick: () -> Unit,
    onSeeAll: () -> Unit,
) {
    val colors = Liquid.colors
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.discover_trending),
                style = DiscoverSectionStyle,
                color = colors.label,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Spacer(Modifier.width(12.dp))
            RegionButton(
                label = region?.let { ChartRegions.name(it.storefront) },
                enabled = region != null,
                onClick = onRegionClick,
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = PageMargin, end = PageMargin, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChartTypeTabs(
                selection = selection,
                reduceMotion = reduceMotion,
                onSelectionChange = onSelectionChange,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.liquid_see_all),
                style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent,
                maxLines = 1,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onSeeAll,
                    )
                    .padding(horizontal = 4.dp, vertical = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RegionButton(label: String?, enabled: Boolean, onClick: () -> Unit) {
    val colors = Liquid.colors
    Row(
        Modifier
            .widthIn(max = 148.dp)
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(colors.tertiaryFill)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 14.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label ?: "…",
            style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) colors.label else colors.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = colors.secondaryLabel,
            modifier = Modifier.padding(start = 2.dp).size(20.dp),
        )
    }
}

@Composable
private fun ChartTypeTabs(
    selection: DiscoverChartSelection,
    reduceMotion: Boolean,
    onSelectionChange: (DiscoverChartSelection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Liquid.colors
    Row(
        modifier
            .clip(CircleShape)
            .background(colors.tertiaryFill)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        DiscoverChartSelection.entries.forEach { option ->
            val selected = selection == option
            val background by animateColorAsState(
                targetValue = if (selected) colors.label else Color.Transparent,
                animationSpec = if (reduceMotion) snap() else spring(stiffness = 700f),
                label = "discoverTabBackground",
            )
            val foreground by animateColorAsState(
                targetValue = if (selected) colors.background else colors.secondaryLabel,
                animationSpec = if (reduceMotion) snap() else spring(stiffness = 700f),
                label = "discoverTabForeground",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(background)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelectionChange(option) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        when (option) {
                            DiscoverChartSelection.Songs -> R.string.discover_tab_songs
                            DiscoverChartSelection.Artists -> R.string.discover_tab_artists
                            DiscoverChartSelection.Albums -> R.string.discover_tab_albums
                        }
                    ),
                    style = LiquidTypography.subheadline.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoverRegionSheet(
    currentRegion: String,
    selectedSetting: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Liquid.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val countries = remember {
        ChartRegions.STOREFRONTS.sortedBy { ChartRegions.name(it).lowercase() }
    }
    val automatic = selectedSetting == HomeCharts.AUTO || !ChartRegions.has(selectedSetting)
    val showAutomatic = query.isBlank() ||
        stringResource(R.string.discover_region_automatic).contains(query.trim(), ignoreCase = true) ||
        stringResource(R.string.discover_region_using, currentRegion).contains(query.trim(), ignoreCase = true)
    val visibleCountries = remember(countries, query) {
        val term = query.trim()
        if (term.isEmpty()) countries else countries.filter { code ->
            ChartRegions.name(code).contains(term, ignoreCase = true) || code.contains(term, ignoreCase = true)
        }
    }
    val selectRegion: (String) -> Unit = { code ->
        onSelect(code)
        scope.launch {
            sheetState.hide()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheetBackground,
        contentColor = colors.label,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 760.dp)) {
            Text(
                text = stringResource(R.string.discover_region_title),
                style = LiquidTypography.title2,
                color = colors.label,
                modifier = Modifier
                    .padding(horizontal = PageMargin)
                    .padding(bottom = 14.dp)
                    .semantics { heading() },
            )
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PageMargin),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.discover_region_search)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.secondaryLabel,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = colors.label,
                    unfocusedTextColor = colors.label,
                    cursorColor = colors.accent,
                    focusedContainerColor = colors.secondaryGroupedBackground,
                    unfocusedContainerColor = colors.secondaryGroupedBackground,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedLeadingIconColor = colors.secondaryLabel,
                    unfocusedLeadingIconColor = colors.secondaryLabel,
                    focusedPlaceholderColor = colors.secondaryLabel,
                    unfocusedPlaceholderColor = colors.secondaryLabel,
                ),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
            ) {
                if (showAutomatic) {
                    item(key = "region_auto") {
                        RegionOption(
                            title = stringResource(R.string.discover_region_automatic),
                            subtitle = stringResource(R.string.discover_region_using, currentRegion),
                            selected = automatic,
                            onClick = { selectRegion(HomeCharts.AUTO) },
                        )
                    }
                }
                items(visibleCountries, key = { "region_$it" }) { code ->
                    RegionOption(
                        title = ChartRegions.name(code),
                        selected = selectedSetting.equals(code, ignoreCase = true),
                        onClick = { selectRegion(code) },
                    )
                }
                if (!showAutomatic && visibleCountries.isEmpty()) {
                    item(key = "region_empty") {
                        Text(
                            text = stringResource(R.string.discover_region_no_results),
                            style = LiquidTypography.subheadline,
                            color = colors.secondaryLabel,
                            modifier = Modifier.padding(horizontal = PageMargin, vertical = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RegionOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    val colors = Liquid.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = PageMargin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = LiquidTypography.body,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.padding(start = 12.dp).size(20.dp),
            )
        }
    }
}
