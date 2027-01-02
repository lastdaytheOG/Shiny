package com.shiny.music.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.shiny.music.R
import com.shiny.music.ui.component.backdrop.Backdrop
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.liquidGlass
import kotlin.math.roundToInt

internal val LocalFloatingSongMenu = staticCompositionLocalOf { false }

// Observe the original touch without consuming clicks, long presses or scrolls.
internal fun Modifier.songMenuAnchor(state: MenuState) = pointerInput(state) {
    awaitEachGesture {
        state.anchor = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
    }
}

internal fun songPanelPosition(anchor: Offset, area: IntSize, panel: IntSize, gap: Int): IntOffset {
    val right = (area.width - panel.width).coerceAtLeast(0)
    val bottom = (area.height - panel.height).coerceAtLeast(0)
    val x = if (anchor.x > area.width / 2f) anchor.x + gap - panel.width else anchor.x - gap
    val y = if (anchor.y > area.height / 2f) anchor.y - panel.height - gap else anchor.y + gap
    return IntOffset(x.roundToInt().coerceIn(0, right), y.roundToInt().coerceIn(0, bottom))
}

@Composable
internal fun FloatingSongSurface(state: MenuState, backdrop: Backdrop) {
    val colors = Liquid.colors
    val instant = rememberReducedMotion() || !CustomizeLook.animations || !android.animation.ValueAnimator.areAnimatorsEnabled()
    val progress = remember { Animatable(if (instant) 1f else 0f) }
    val open = state.isVisible
    val sheet = remember(state.content) { com.shiny.music.ui.liquid.SheetAtmosphere() }
    val anchor = remember(state.content) { state.anchor }
    LaunchedEffect(open, instant) {
        if (instant) progress.snapTo(if (open) 1f else 0f)
        else if (open) progress.animateTo(1f, tween(330, easing = CubicBezierEasing(.18f, .88f, .22f, 1f)))
        else progress.animateTo(0f, tween(155, easing = FastOutLinearInEasing))
        if (!open && !state.isVisible) state.floating = false
    }
    BackHandler { state.dismiss() }
    val label = stringResource(R.string.liquid_more_options)
    val shape = RoundedCornerShape(30.dp)
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val left = insets.calculateLeftPadding(direction) + 14.dp
    val top = insets.calculateTopPadding() + 10.dp
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Color.Black, alpha = progress.value * .24f)
        }.clickable(remember { MutableInteractionSource() }, null,
            onClickLabel = stringResource(R.string.close), onClick = state::dismiss))
        var pivot by remember { mutableStateOf(TransformOrigin.Center) }
        Layout(
            modifier = Modifier.fillMaxSize().padding(insets).padding(horizontal = 14.dp, vertical = 10.dp),
            content = {
                val baseTint = if (colors.isDark) colors.secondaryBackground.copy(alpha = .67f)
                    else colors.background.copy(alpha = .78f)
                val tint = com.shiny.music.ui.liquid.cachedSheetColor(sheet, baseTint)
                Column(Modifier.graphicsLayer {
                    val p = progress.value
                    transformOrigin = pivot
                    scaleX = .64f + .36f * p
                    scaleY = .46f + .54f * p
                    alpha = (p * 2f).coerceAtMost(1f)
                }.liquidGlass(shape, GlassKind.Thick, tint = tint, backdrop = backdrop)
                    .clip(shape)
                    // Hit-test blank space inside the panel without stealing list gestures.
                    .pointerInput(open) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (!open) event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    .semantics {
                        paneTitle = label
                        isTraversalGroup = true
                        dismiss { state.dismiss(); true }
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp)
                    .graphicsLayer {
                        val p = progress.value
                        alpha = ((p - .22f) / .78f).coerceIn(0f, 1f)
                        translationY = (pivot.pivotFractionY - .5f) * 26.dp.toPx() * (1f - p)
                    }) {
                    val scope = this
                    CompositionLocalProvider(com.shiny.music.ui.liquid.LocalSheetAtmosphere provides sheet, LocalFloatingSongMenu provides true, LocalContentColor provides colors.label) {
                        key(state.content) { state.content(scope) }
                    }
                }
            },
        ) { children, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val width = (w * .81f).roundToInt().coerceIn(minOf(w, 274.dp.roundToPx()), minOf(w, 340.dp.roundToPx()))
            val panel = children.single().measure(Constraints(minWidth = width, maxWidth = width, maxHeight = h))
            val touch = if (anchor.isSpecified) anchor - Offset(left.toPx(), top.toPx()) else Offset(w.toFloat(), 0f)
            val at = songPanelPosition(touch, IntSize(w, h), IntSize(width, panel.height), 10.dp.roundToPx())
            pivot = TransformOrigin(((touch.x - at.x) / width.coerceAtLeast(1)).coerceIn(0f, 1f),
                ((touch.y - at.y) / panel.height.coerceAtLeast(1)).coerceIn(0f, 1f))
            layout(w, h) { panel.place(at.x, at.y) }
        }
    }
}

@Composable
internal fun SongMenuRule() {
    Spacer(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 4.dp)
        .height(1.dp).background(if (Liquid.colors.themed) Liquid.colors.panelSeparator else Liquid.colors.label.copy(alpha = .13f)))
}
