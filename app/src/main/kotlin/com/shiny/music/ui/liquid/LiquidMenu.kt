package com.shiny.music.ui.liquid

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shiny.music.ui.theme.pressScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** One line of a [LiquidPullDownMenu]. */
sealed interface MenuEntry

/** A choice. [checked] puts the iOS checkmark in front of it; [icon] sits at the trailing edge. */
class MenuAction(
    val title: String,
    val icon: ImageVector? = null,
    val checked: Boolean = false,
    val destructive: Boolean = false,
    val subtitle: String? = null,
    val onClick: () -> Unit,
) : MenuEntry

/** The thick band iOS draws between groups of a menu. */
data object MenuDivider : MenuEntry

/** A small grey caption at the head of a group. */
class MenuHeader(val title: String) : MenuEntry

/**
 * iOS's pull-down menu: a rounded, frosted panel that springs out of the button that
 * opened it and dismisses on any tap outside. Place it next to its anchor — inside the
 * same `Box` as the button — and it positions itself below (or above, when there is no
 * room) aligned to the anchor's leading or trailing edge.
 *
 * It lives in its own window, where it cannot sample the page behind it, so the material
 * is the thick near-opaque one iOS uses for menus rather than refracting glass.
 */
@Composable
fun LiquidPullDownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    alignEnd: Boolean = true,
    width: androidx.compose.ui.unit.Dp = 250.dp,
) {
    LiquidMenuPopup(expanded, onDismiss, alignEnd, width) {
        val colors = Liquid.colors
        val band = if (colors.isDark) Color.Black.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.07f)
        var previousWasItem = false
        entries.forEach { entry ->
            when (entry) {
                is MenuHeader -> {
                    Text(
                        entry.title,
                        style = LiquidTypography.footnote,
                        color = colors.secondaryLabel,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                    )
                    previousWasItem = false
                }
                MenuDivider -> {
                    Box(Modifier.fillMaxWidth().height(8.dp).background(band))
                    previousWasItem = false
                }
                is MenuAction -> {
                    if (previousWasItem) Hairline()
                    MenuRow(entry, onDismiss)
                    previousWasItem = true
                }
            }
        }
    }
}

@Composable
internal fun LiquidMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    alignEnd: Boolean,
    width: androidx.compose.ui.unit.Dp,
    initialScale: Float = 0.82f,
    content: @Composable () -> Unit,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (visible.isIdle && !visible.targetState) return

    val density = LocalDensity.current
    val provider = remember(alignEnd, density) {
        PullDownPositionProvider(
            alignEnd = alignEnd,
            gapPx = with(density) { 8.dp.roundToPx() },
            marginPx = with(density) { 12.dp.roundToPx() },
        )
    }
    val colors = Liquid.colors
    val surface = if (colors.isDark) colors.raised(Color(0xFF252527)) else Color(0xFFF7F7F8)
    val instant = com.shiny.music.ui.liquid.appearance.rememberReducedMotion() ||
        !com.shiny.music.ui.liquid.customize.CustomizeLook.animations

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        val transition = rememberTransition(visible, label = "pullDown")
        val progress by transition.animateFloat(
            transitionSpec = { if (instant) tween(0) else if (targetState) spring(dampingRatio = 0.94f, stiffness = 540f) else tween(130) },
            label = "pullDownProgress",
        ) { if (it) 1f else 0f }
        val shape = RoundedCornerShape(22.dp)
        Column(
            Modifier
                .width(width)
                .heightIn(max = 460.dp)
                .graphicsLayer {
                    val p = progress
                    val scale = initialScale + (1f - initialScale) * p
                    scaleX = scale
                    scaleY = scale
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = provider.origin
                    this.shape = shape
                    clip = true
                    shadowElevation = 22.dp.toPx() * p.coerceIn(0f, 1f)
                }
                .then(if (opticalGlassEnabled()) Modifier.opticalPanel(shape, surface.copy(alpha = 0.94f)) else Modifier.background(surface))
                .verticalScroll(rememberScrollState()),
        ) {
            content()
        }
    }
}

@Composable
private fun MenuRow(action: MenuAction, onDismiss: () -> Unit) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val tint = if (action.destructive) (if (colors.themed) colors.destructive else Color(0xFFFF3B30)) else colors.label
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .pressScale(interaction, 0.985f)
            .clickable(interactionSource = interaction, indication = rememberRowHighlight()) {
                onDismiss()
                action.onClick()
            }
            .padding(start = 12.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
            if (action.checked) Icon(Icons.Rounded.Check, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(action.title, style = LiquidTypography.body, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!action.subtitle.isNullOrBlank()) {
                Text(action.subtitle, style = LiquidTypography.footnote, color = colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action.icon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(action.icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Below the anchor when it fits, above it otherwise; edge-aligned to the anchor and kept
 * inside the window's margins. It records which way it went so the panel can grow out
 * of the right corner.
 */
private class PullDownPositionProvider(
    private val alignEnd: Boolean,
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    var origin by mutableStateOf(TransformOrigin.Center)
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val fromRight = alignEnd != (layoutDirection == LayoutDirection.Rtl)
        val rawX = if (fromRight) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = rawX.coerceIn(marginPx, maxX)
        val below = anchorBounds.bottom + gapPx
        val above = anchorBounds.top - gapPx - popupContentSize.height
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val opensUp = below > maxY && anchorBounds.top > windowSize.height - anchorBounds.bottom
        val y = (if (opensUp) above else below).coerceIn(marginPx, maxY)
        origin = TransformOrigin(
            ((anchorBounds.center.x - x).toFloat() / popupContentSize.width.coerceAtLeast(1)).coerceIn(0f, 1f),
            ((anchorBounds.center.y - y).toFloat() / popupContentSize.height.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
        return IntOffset(x, y)
    }
}

/**
 * An iOS alert: a centred, rounded panel with a bold title, a short message and two
 * capsule buttons — Cancel on the left, the action on the right (red when it destroys
 * something). It pops in slightly large and settles, as iOS alerts do.
 */
@Composable
fun LiquidAlert(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
    dismissLabel: String = androidx.compose.ui.res.stringResource(android.R.string.cancel),
    destructive: Boolean = false,
) {
    val colors = Liquid.colors
    val surface = if (colors.isDark) colors.raised(Color(0xFF2C2C2E)) else Color(0xFFF9F9F9)
    val instant = com.shiny.music.ui.liquid.appearance.rememberReducedMotion() ||
        !com.shiny.music.ui.liquid.customize.CustomizeLook.animations
    val appear = remember { androidx.compose.animation.core.Animatable(if (instant) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(instant) {
        if (instant) appear.snapTo(1f)
        else appear.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 520f))
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(300.dp)
                .graphicsLayer {
                    val p = appear.value
                    val s = 1.12f - 0.12f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                    shape = RoundedCornerShape(30.dp)
                    clip = true
                }
                .then(if (opticalGlassEnabled()) Modifier.opticalPanel(RoundedCornerShape(30.dp), surface.copy(alpha = 0.94f)) else Modifier.background(surface))
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = LiquidTypography.headline,
                color = colors.label,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    message,
                    style = LiquidTypography.subheadline,
                    color = colors.secondaryLabel,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                AlertButton(dismissLabel, colors.fill, colors.label, Modifier.weight(1f), onDismiss)
                AlertButton(
                    confirmLabel,
                    if (destructive) (if (colors.themed) colors.destructive else Color(0xFFFF3B30)) else colors.accent,
                    if (!colors.themed) Color.White else if (destructive) accessibleOnAccent(colors.destructive) else colors.onAccent,
                    Modifier.weight(1f),
                ) {
                    onDismiss()
                    onConfirm()
                }
            }
        }
    }
}

@Composable
private fun AlertButton(label: String, container: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(48.dp)
            .pressScale(interaction, 0.965f)
            .graphicsLayer {
                shape = androidx.compose.foundation.shape.CircleShape
                clip = true
            }
            .background(container)
            .clickable(interactionSource = interaction, indication = rememberRowHighlight(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = LiquidTypography.headline, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
