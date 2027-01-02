package com.shiny.music.ui.liquid.settings

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.shiny.music.ui.liquid.opticalPanel
import com.shiny.music.ui.liquid.opticalGlassEnabled
import com.shiny.music.ui.liquid.opticalResponse
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shiny.music.ui.liquid.Hairline
import com.shiny.music.ui.liquid.LargeTitlePage
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.theme.AppMotion
import com.shiny.music.ui.theme.pressScale
import kotlin.math.roundToInt

/**
 * Shiny's settings language.
 *
 * Deliberately *not* the platform settings idiom: no inset cards floating on a grey
 * ground, no coloured glyph plate beside every row. A settings screen here is a quiet
 * page of type — a small tracked section label, rows of plain text on the page's own
 * ground, hairlines between them that start where the text starts, and the accent spent
 * only on the things you can change (a switch, a tick, a slider's fill).
 *
 * The hierarchy carries the design, so the page reads the same in light, dark and AMOLED,
 * and an added row never needs a colour chosen for it.
 *
 * The index (`SettingsHomeScreen`) is the one exception: a list of places to go rather than
 * of things to change, it is set in panels with a plate behind each glyph.
 */

/** Left/right page gutter for every settings row. */
val SettingsGutter = PageMargin

/** Where hairlines begin: flush with the text column, never the screen edge. */
private val SeparatorIndent = PageMargin

private val RowMinHeight = 56.dp

internal val SettingsCardMargin = 20.dp
private val SettingsCardShape = RoundedCornerShape(20.dp)

@Composable
private fun settingsCardShape(): RoundedCornerShape {
    val scale = Liquid.colors.corners
    return if (scale == 1f) SettingsCardShape else remember(scale) { RoundedCornerShape((20f * scale).coerceIn(8f, 28f).dp) }
}
private val RowInset = 18.dp

@Composable
private fun rowInset(): Dp = if (Liquid.colors.airy) 0.dp else RowInset

private val GlyphBoxSize = 32.dp

@Composable
internal fun settingsGround(): Color = if (Liquid.colors.isDark) Liquid.colors.groupedBackground else Liquid.colors.groupedBackground

@Composable
internal fun settingsCard(): Color = if (Liquid.colors.isDark) Liquid.colors.secondaryGroupedBackground else Color.White

@Composable
internal fun settingsCell(): Color = if (Liquid.colors.isDark) Liquid.colors.cell else Color.White

@Composable
internal fun settingsCardRim(): Brush? {
    if (com.shiny.music.ui.liquid.opticalGlassEnabled()) return com.shiny.music.ui.liquid.Rim
    val colors = Liquid.colors
    val rim = colors.panelRim
    if (rim.alpha == 0f) return null
    val scene = colors.scene
    if (scene?.kind == com.shiny.music.ui.liquid.customize.ThemeBackdrop.Horizon) return remember(scene) {
        Brush.linearGradient(listOf(scene.first.copy(alpha = 0.70f), scene.first.copy(alpha = 0.14f), scene.second.copy(alpha = 0.60f)))
    }
    if (colors.themed && colors.cell == Color.Black) return remember(rim) { androidx.compose.ui.graphics.SolidColor(rim) }
    return remember(rim) {
        Brush.verticalGradient(
            0f to rim.copy(alpha = rim.alpha * 0.85f),
            0.5f to rim.copy(alpha = rim.alpha * 0.28f),
            1f to rim.copy(alpha = rim.alpha * 0.35f),
        )
    }
}

/** The search pill every settings page opens with; on a page it takes you to the index's search. */
object SettingsSearchRequest {
    var pending: Boolean = false
}

@Composable
internal fun SettingsSearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val rim = settingsCardRim()
    Row(
        modifier
            .padding(horizontal = SettingsCardMargin)
            .fillMaxWidth()
            .height(48.dp)
            .pressScale(interaction, 0.985f)
            .then(
                if (opticalGlassEnabled()) Modifier.opticalResponse(CircleShape, false).opticalPanel(CircleShape, settingsCell())
                else Modifier.clip(CircleShape).background(settingsCard())
                    .then(if (rim != null) Modifier.border(0.5.dp, rim, CircleShape) else Modifier)
            )
            .combinedClickable(interactionSource = interaction, indication = rememberRowHighlight(), onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.secondaryLabel,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text("Search settings", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.secondaryLabel, maxLines = 1)
    }
}

/** A settings destination: large title, back button, page ground. */
@Composable
fun SettingsPage(
    title: String,
    navController: NavController,
    state: LazyListState = rememberLazyListState(),
    background: Color = settingsGround(),
    search: Boolean = false,
    hideBarOnScroll: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    LargeTitlePage(
        title = title,
        state = state,
        background = background,
        hideBarOnScroll = hideBarOnScroll,
        navigationButton = { LiquidBackButton(onClick = { navController.navigateUp() }) },
        content = {
            if (search) {
                item(key = "settings_search") {
                    SettingsSearchPill(
                        onClick = {
                            SettingsSearchRequest.pending = true
                            if (!navController.popBackStack("settings", inclusive = false)) navController.navigate("settings")
                        },
                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                    )
                }
            }
            content()
        },
    )
}

/**
 * A named block of rows.
 *
 * The label is the only decoration: 12sp, tracked, secondary. Groups are separated by
 * space rather than by boxes, which is what keeps a long settings page calm.
 */
@Composable
fun SettingsSection(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rim = settingsCardRim()
    val cardShape = settingsCardShape()
    val airy = Liquid.colors.airy
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            SettingsSectionLabel(
                title = title,
                modifier = Modifier.padding(start = SettingsCardMargin + (if (airy) 0.dp else 6.dp), end = SettingsGutter, top = if (airy) 36.dp else 22.dp, bottom = if (airy) 4.dp else 8.dp),
            )
        } else {
            Spacer(Modifier.height(16.dp))
        }
        Column(
            Modifier
                .padding(horizontal = SettingsCardMargin)
                .fillMaxWidth()
                .then(
                    if (opticalGlassEnabled()) Modifier.opticalPanel(cardShape, settingsCell())
                    else Modifier.clip(cardShape).background(settingsCell())
                        .then(if (rim != null) Modifier.border(if (Liquid.colors.themed) 1.dp else 0.5.dp, rim, cardShape) else Modifier)
                )
                .padding(vertical = 2.dp),
            content = content,
        )
        if (footer != null) {
            Text(
                text = footer,
                style = LiquidTypography.footnote,
                color = Liquid.colors.secondaryLabel,
                modifier = Modifier.padding(start = SettingsCardMargin + 6.dp, end = SettingsGutter, top = 8.dp),
            )
        }
    }
}

/** The label over a block of rows: small, restrained, secondary. */
@Composable
fun SettingsSectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        color = Liquid.colors.secondaryLabel,
        modifier = modifier,
    )
}

/**
 * The one row shape every setting is built from: title, optional supporting line, an
 * optional trailing control, and a hairline under it.
 *
 * [glyph] is optional on purpose — only the index page uses one, so that scanning ten
 * destinations is fast, while a page of switches stays unornamented.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    glyph: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    highlighted: Boolean = false,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = Liquid.colors
    val interaction = remember { MutableInteractionSource() }
    val clickable = enabled && onClick != null
    val titleColor = when {
        !enabled -> colors.tertiaryLabel
        destructive -> colors.destructive
        else -> colors.label
    }

    Box(
        modifier
            .fillMaxWidth()
            .then(if (clickable) Modifier.pressScale(interaction, 0.985f) else Modifier)
            .then(if (highlighted) Modifier.background(colors.accent.copy(alpha = 0.10f)) else Modifier)
            .combinedClickable(
                interactionSource = interaction,
                indication = rememberRowHighlight(),
                enabled = clickable,
                onClick = { onClick?.invoke() },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RowMinHeight)
                .padding(horizontal = rowInset(), vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                Box(
                    Modifier
                        .size(GlyphBoxSize)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (colors.airy) Color.Transparent else if (colors.isDark) colors.tertiaryFill else colors.quaternaryFill),
                    contentAlignment = if (colors.airy) Alignment.CenterStart else Alignment.Center,
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.label) { glyph() }
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.2).sp,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal,
                        color = if (enabled) colors.secondaryLabel else colors.tertiaryLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (!value.isNullOrBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = value,
                    style = LiquidTypography.body,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
            if (chevron) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (divider) {
            val indent = if (glyph != null) rowInset() + GlyphBoxSize + 14.dp else rowInset()
            Hairline(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(end = rowInset()),
                startIndent = indent,
                color = colors.panelSeparator,
            )
        }
    }
}

/** A row that opens another page. */
@Composable
fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    glyph: (@Composable () -> Unit)? = null,
    badge: Boolean = false,
    divider: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        value = value,
        glyph = glyph,
        modifier = modifier,
        chevron = true,
        divider = divider,
        trailing = if (badge) {
            {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Liquid.colors.destructive)
                )
            }
        } else null,
        onClick = onClick,
    )
}

/** A row whose whole surface toggles a switch. */
@Composable
fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    divider: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        enabled = enabled,
        divider = divider,
        trailing = {
            SettingsSwitch(
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
            )
        },
        onClick = { onCheckedChange(!checked) },
    )
}

/**
 * A choice that opens in place.
 *
 * Tapping the row unfolds its options underneath it with a tick against the current one —
 * no dialog, no second surface, and the page never loses its position.
 */
@Composable
fun <T> SettingsChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    optionSubtitle: ((T) -> String?)? = null,
    enabled: Boolean = true,
    divider: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (reduceMotion) snap() else AppMotion.Control,
        label = "choiceChevron",
    )

    Column(modifier.fillMaxWidth()) {
        SettingsRow(
            title = title,
            subtitle = subtitle,
            value = label(selected),
            enabled = enabled,
            divider = divider && !expanded,
            trailing = {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            },
            onClick = { expanded = !expanded },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically() + fadeIn(tween(180)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically() + fadeOut(tween(140)),
        ) {
            Column(Modifier.background(colors.quaternaryFill)) {
                options.forEachIndexed { index, option ->
                    val isSelected = option == selected
                    SettingsRow(
                        title = label(option),
                        subtitle = optionSubtitle?.invoke(option),
                        divider = divider || index != options.lastIndex,
                        trailing = {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (isSelected) colors.accent else Color.Transparent,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/** A labelled value with a slider under it. */
@Composable
fun SettingsSliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    valueLabel: String? = null,
    steps: Int = 0,
    subtitle: String? = null,
    divider: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = Liquid.colors
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = rowInset())
                .padding(top = 12.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.label,
                    modifier = Modifier.weight(1f),
                )
                if (valueLabel != null) {
                    Text(
                        text = valueLabel,
                        style = LiquidTypography.body.copy(fontFeatureSettings = "tnum"),
                        color = colors.secondaryLabel,
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            SettingsSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                onValueChangeFinished = onValueChangeFinished,
            )
        }
        if (divider) {
            Hairline(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(end = rowInset()),
                startIndent = rowInset(),
                color = colors.panelSeparator,
            )
        }
    }
}

/**
 * Shiny's slider: track fills with accent, circular thumb glides with finger and emphasizes cleanly.
 */
@Composable
fun SettingsSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    var dragging by remember { mutableStateOf(false) }
    val knobSize by animateDpAsState(
        targetValue = if (dragging) 22.dp else 18.dp,
        animationSpec = if (reduceMotion) snap() else AppMotion.ControlDp,
        label = "sliderKnob",
    )
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    fun emit(xFraction: Float) {
        val raw = valueRange.start + xFraction.coerceIn(0f, 1f) * span
        val snapped = if (steps > 0) {
            val stepSize = span / (steps + 1)
            valueRange.start + (((raw - valueRange.start) / stepSize).roundToInt() * stepSize)
        } else {
            raw
        }
        onValueChange(snapped.coerceIn(valueRange.start, valueRange.endInclusive))
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(valueRange, steps) {
                detectTapGestures(
                    onTap = { offset ->
                        emit(offset.x / size.width)
                        onValueChangeFinished?.invoke()
                    },
                )
            }
            .pointerInput(valueRange, steps) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        emit(offset.x / size.width)
                    },
                    onDragEnd = {
                        dragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        dragging = false
                        onValueChangeFinished?.invoke()
                    },
                ) { change, _ ->
                    change.consume()
                    emit(change.position.x / size.width)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val trackHeight = 4.5.dp.toPx()
            val knobPx = knobSize.toPx()
            val usable = (size.width - knobPx).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val knobX = knobPx / 2f + usable * fraction

            drawRoundRect(
                color = colors.fill,
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f),
            )
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(knobX, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.22f),
                radius = knobPx / 2f + 1.dp.toPx(),
                center = Offset(knobX, centerY + 0.8.dp.toPx()),
            )
            drawCircle(
                color = Color.White,
                radius = knobPx / 2f,
                center = Offset(knobX, centerY),
            )
        }
    }
}

/** A read-only fact: a label on the left, its value on the right. */
@Composable
fun SettingsValueRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        value = value,
        modifier = modifier,
        divider = divider,
    )
}

/** A row that performs an action; [destructive] paints it in the warning colour. */
@Composable
fun SettingsActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    divider: Boolean = true,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        destructive = destructive,
        enabled = enabled,
        divider = divider,
        onClick = onClick,
    )
}

/** The quiet monochrome glyph used on index rows. */
@Composable
fun settingsGlyph(icon: ImageVector): @Composable () -> Unit = {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Liquid.colors.secondaryLabel,
        modifier = Modifier.size(21.dp),
    )
}

/** The same, for the drawable-backed glyphs the project already ships. */
@Composable
fun settingsGlyph(painter: Painter): @Composable () -> Unit = {
    Icon(
        painter = painter,
        contentDescription = null,
        tint = Liquid.colors.secondaryLabel,
        modifier = Modifier.size(21.dp),
    )
}

/** A short paragraph of explanation, used under a section that needs one. */
@Composable
fun SettingsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LiquidTypography.footnote,
        color = Liquid.colors.secondaryLabel,
        modifier = modifier.padding(horizontal = rowInset(), vertical = 8.dp),
    )
}

/**
 * The header a settings page can carry above its first section: a line of type that says
 * what the page is for, in place of an illustration.
 */
@Composable
fun SettingsIntro(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LiquidTypography.subheadline,
        color = Liquid.colors.secondaryLabel,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SettingsGutter, end = SettingsGutter, top = 2.dp, bottom = 4.dp),
    )
}

/** A segmented row of choices, for a setting with two or three equal options. */
@Composable
fun <T> SettingsSegmentedRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = true,
) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    val selectedIndex = options.indexOf(selected)
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = rowInset())
                .padding(top = 12.dp, bottom = 14.dp),
        ) {
            Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.label)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = LiquidTypography.footnote,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.quaternaryFill)
                    .padding(3.dp),
            ) {
                val count = options.size.coerceAtLeast(1)
                val gap = 3.dp
                val segmentW = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(0.dp)
                val pillFill = if (colors.selection != null) colors.accent else if (colors.isDark) Color.White else colors.accent
                val pillText = if (colors.selection != null) colors.onAccent else if (colors.isDark) Color(0xFF0A0A0C) else colors.onAccent
                if (selectedIndex >= 0) {
                    val indicatorX by animateDpAsState(
                        targetValue = (segmentW + gap) * selectedIndex,
                        animationSpec = if (reduceMotion) snap() else AppMotion.ControlDp,
                        label = "segmentIndicator",
                    )
                    Box(
                        Modifier
                            .offset(x = indicatorX)
                            .width(segmentW)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(pillFill),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    options.forEach { option ->
                        val isSelected = option == selected
                        val interaction = remember { MutableInteractionSource() }
                        val ink by animateColorAsState(
                            targetValue = if (isSelected) pillText else colors.label,
                            animationSpec = if (reduceMotion) snap() else tween(140),
                            label = "segmentText",
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onSelect(option) },
                                )
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label(option),
                                style = LiquidTypography.footnote.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (divider) {
            Hairline(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(end = rowInset()),
                startIndent = rowInset(),
                color = colors.panelSeparator,
            )
        }
    }
}

/** Space between the last section and the bottom of a page. */
@Composable
fun SettingsTailSpace(height: Dp = 28.dp) = Spacer(Modifier.height(height))

@Composable
fun SettingsSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = Liquid.colors
    val reduceMotion = rememberReducedMotion()
    val travel by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else AppMotion.Control,
        label = "switch",
    )
    val trackOff = if (colors.isDark) colors.raised(Color(0xFF2C2C2E)) else Color(0xFFE5E5EA)
    val trackOn = colors.accent
    val rimOff = if (colors.themed) colors.gray3 else if (colors.isDark) Color(0xFF48484A) else Color(0xFFD1D1D6)
    val thumbOff = if (colors.themed) colors.secondaryLabel else if (colors.isDark) Color(0xFFAEAEB2) else Color.White
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.foundation.Canvas(
        modifier
            .size(width = 51.dp, height = 31.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.combinedClickable(interactionSource = interaction, indication = null, role = androidx.compose.ui.semantics.Role.Switch) { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            ),
    ) {
        val r = size.height / 2f
        drawRoundRect(androidx.compose.ui.graphics.lerp(trackOff, trackOn, travel), cornerRadius = CornerRadius(r))
        if (travel < 1f) {
            drawRoundRect(rimOff.copy(alpha = 1f - travel), cornerRadius = CornerRadius(r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        val pad = 2.5.dp.toPx()
        val thumbR = r - pad
        val x = pad + thumbR + (size.width - 2 * (pad + thumbR)) * travel
        drawCircle(Color.Black.copy(alpha = 0.14f), radius = thumbR, center = Offset(x, r + 1.dp.toPx()))
        drawCircle(androidx.compose.ui.graphics.lerp(thumbOff, Color.White, travel), radius = thumbR, center = Offset(x, r))
    }
}
