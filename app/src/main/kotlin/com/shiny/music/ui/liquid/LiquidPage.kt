package com.shiny.music.ui.liquid

import com.shiny.music.ui.liquid.customize.pageGround
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.shiny.music.ui.component.backdrop.Backdrop
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.viewmodels.ListScroll
import kotlinx.coroutines.launch

/** Height of the navigation bar row that floats under the status bar. */
val NavBarHeight = 52.dp

@Composable
fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
private fun PageBar(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = children[0].measure(loose.copy(maxWidth = width / 2))
        val end = children[2].measure(loose.copy(maxWidth = width - start.width))
        val gap = 8.dp.roundToPx()
        val side = maxOf(start.width, end.width) + gap
        val centered = width - 2 * side >= 100.dp.roundToPx()
        val left = if (centered) side else start.width + gap
        val right = if (centered) side else end.width + gap
        val title = children[1].measure(loose.copy(maxWidth = (width - left - right).coerceAtLeast(0)))
        layout(width, height) {
            start.placeRelative(0, (height - start.height) / 2)
            title.placeRelative(left + (width - left - right - title.width).coerceAtLeast(0) / 2, (height - title.height) / 2)
            end.placeRelative(width - end.width, (height - end.height) / 2)
        }
    }
}

/**
 * A tab root in the iOS idiom: a large bold title that scrolls with the content, a small
 * centred title that takes over once it has gone, and glass buttons floating above a
 * progressive blur instead of a bar with a background.
 *
 * Glass inside [content] never samples the page's own backdrop (it cannot refract
 * something that contains itself), so the backdrop is provided to the bar only.
 */
@Composable
fun LargeTitlePage(
    title: String,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    background: Color = Liquid.colors.background,
    navigationButton: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleAccessory: (@Composable RowScope.() -> Unit)? = null,
    scrollToTopSignal: NavController? = null,
    bottomPadding: Dp = liquidBottomPadding(),
    behind: @Composable BoxScope.() -> Unit = {},
    hideBarOnScroll: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val colors = Liquid.colors
    val density = LocalDensity.current
    val topInset = statusBarHeight()
    val away = if (hideBarOnScroll) rememberScrollAway(state) else null
    val backdrop = rememberLiquidBackdrop(background)
    val collapseDistancePx = with(density) { 34.dp.toPx() }

    if (scrollToTopSignal != null) {
        ScrollToTopEffect(scrollToTopSignal, state)
    }

    Box(
        modifier
            .fillMaxSize()
            .pageGround(background)
    ) {
        behind()
        CompositionLocalProvider(LocalLiquidBackdrop provides null) {
            LazyColumn(
                state = state,
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop),
                contentPadding = PaddingValues(top = topInset + NavBarHeight - 6.dp, bottom = bottomPadding),
            ) {
                item(key = "liquid_large_title", contentType = "large_title") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = PageMargin, end = PageMargin - 4.dp, bottom = 4.dp)
                            .graphicsLayer {
                                val offset = if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else collapseDistancePx * 2
                                val t = ((offset / collapseDistancePx - 0.25f) / 0.7f).coerceIn(0f, 1f)
                                alpha = 1f - t * t * (3f - 2f * t)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = LiquidTypography.largeTitle,
                            color = colors.label,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        titleAccessory?.invoke(this)
                    }
                }
                content()
            }
        }

        ScrollEdgeEffect(
            backdrop = backdrop,
            background = background,
            modifier = Modifier
                .fillMaxWidth()
                .height(topInset + NavBarHeight + 18.dp),
            alpha = {
                val edge = if (state.firstVisibleItemIndex > 0) 1f
                else (state.firstVisibleItemScrollOffset / (collapseDistancePx * 0.6f)).coerceIn(0f, 1f)
                edge * (1f - (away?.value ?: 0f) * 0.7f)
            },
        )

        CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
            PageBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topInset)
                    .height(NavBarHeight)
                    .then(
                        if (away != null) {
                            Modifier.graphicsLayer {
                                val h = away.value
                                translationY = -(NavBarHeight.toPx() * 0.6f) * h
                                alpha = 1f - h
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 14.dp),
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    navigationButton?.invoke()
                }
                Box(contentAlignment = Alignment.Center) {
                    if (!hideBarOnScroll) Text(
                        text = title,
                        style = LiquidTypography.headline,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            val offset = if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else collapseDistancePx * 2
                            val t = ((offset / collapseDistancePx - 0.6f) / 0.4f).coerceIn(0f, 1f)
                            alpha = t * t * (3f - 2f * t)
                        },
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

/**
 * The floating bar of a pushed page (album, artist, playlist): a glass back button, glass
 * actions, and a title that fades in over a progressive blur once the page's own header
 * has scrolled away.
 */
@Composable
fun BoxScope.DetailTopBar(
    backdrop: Backdrop?,
    title: String,
    onBack: () -> Unit,
    titleAlpha: () -> Float,
    modifier: Modifier = Modifier,
    edgeBackdrop: com.shiny.music.ui.component.backdrop.backdrops.LayerBackdrop? = null,
    edgeBackground: Color = Liquid.colors.background,
    contentColor: Color = Liquid.colors.label,
    onBackLongClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val topInset = statusBarHeight()
    if (edgeBackdrop != null) {
        ScrollEdgeEffect(
            backdrop = edgeBackdrop,
            background = edgeBackground,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topInset + NavBarHeight + 18.dp),
            alpha = titleAlpha,
        )
    }
    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
        PageBar(
            modifier = modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset)
                .height(NavBarHeight)
                .padding(horizontal = 14.dp),
        ) {
            Box(contentAlignment = Alignment.CenterStart) {
                GlassIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    onClick = onBack,
                    onLongClick = onBackLongClick,
                    iconSize = 28.dp,
                    tint = contentColor,
                )
            }
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = title,
                    style = LiquidTypography.headline,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = titleAlpha() },
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

@Composable
fun rememberListState(scroll: ListScroll): LazyListState {
    val state = rememberLazyListState(scroll.index, scroll.offset)
    DisposableEffect(state, scroll) {
        onDispose {
            scroll.index = state.firstVisibleItemIndex
            scroll.offset = state.firstVisibleItemScrollOffset
        }
    }
    return state
}

/** Scrolls [state] to the top when the current tab is re-selected in the tab bar. */
@Composable
fun ScrollToTopEffect(navController: NavController, state: LazyListState) {
    val entry by navController.currentBackStackEntryAsState()
    val flow = entry?.savedStateHandle?.getStateFlow("scrollToTop", false)
    val signal = flow?.collectAsState()
    val current = LocalPageIsCurrent.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(signal?.value, current) {
        if (signal?.value == true && current) {
            entry?.savedStateHandle?.set("scrollToTop", false)
            scope.launch { state.animateScrollToItem(0) }
        }
    }
}

val LocalPageIsCurrent = compositionLocalOf { true }

/** A glass back button for pages that draw their own bars. */
@Composable
fun LiquidBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassIconButton(icon = Icons.Rounded.ChevronLeft, onClick = onClick, iconSize = 28.dp, modifier = modifier)
}

/** Handles the system back press for an in-page mode (e.g. a search overlay). */
@Composable
fun ModeBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
fun VerticalSpace(height: Dp) = Spacer(Modifier.height(height))
