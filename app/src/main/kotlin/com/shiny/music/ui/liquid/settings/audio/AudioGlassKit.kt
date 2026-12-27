package com.shiny.music.ui.liquid.settings.audio

import androidx.lifecycle.repeatOnLifecycle
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.customize.pageGround
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.ui.component.backdrop.backdrops.LayerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.layerBackdrop
import com.shiny.music.ui.component.backdrop.backdrops.rememberLayerBackdrop
import com.shiny.music.ui.liquid.GlassKind
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.ui.liquid.LiquidBackButton
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.liquid.liquidBottomPadding
import com.shiny.music.ui.liquid.liquidGlass
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.liquid.statusBarHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal val LocalAudioGlassBackdrop = compositionLocalOf<LayerBackdrop?> { null }

internal object AudioGlassTokens {
    val CyanGlow = Color(0xFF56CCF2)
    val EmeraldGlow = Color(0xFF52E3B4)
    val WarmAmber = Color(0xFFF2B66D)
    val CoralRose = Color(0xFFF28BA8)

    val BandPalette = listOf(
        Color(0xFF56CCF2),
        Color(0xFF5CE0C4),
        Color(0xFF7BE88C),
        Color(0xFFD9E673),
        Color(0xFFF2B66D),
        Color(0xFFF29278),
        Color(0xFFF28BA8),
        Color(0xFF8AA8FF),
    )

    fun bandColor(index: Int): Color = BandPalette[index % BandPalette.size]

    val ActiveRim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.44f),
            Color.White.copy(alpha = 0.11f),
            Color.White.copy(alpha = 0.24f),
        ),
    )

    val SubtleRim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.18f),
            Color.White.copy(alpha = 0.05f),
        ),
    )

    val TitleStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.04).em,
        color = Color.White,
    )

    val SectionTitleStyle = TextStyle(
        fontFamily = InterText,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.02.em,
        color = Color.White.copy(alpha = 0.56f),
    )
}

/**
 * Full-screen obsidian acoustic stage with captured tonal glow backdrop so every Liquid Glass
 * card, slider, switch, and visualizer refracts cleanly with SHINY's signature glass aesthetic.
 */
@Composable
internal fun AudioGlassPage(
    title: String,
    subtitle: String? = null,
    navController: NavController,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    val ground = if (Liquid.colors.themed) Liquid.colors.background else Color.Black

    Box(Modifier.fillMaxSize().background(ground)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .pageGround(ground),
        )

        CompositionLocalProvider(LocalAudioGlassBackdrop provides backdrop) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = statusBarHeight() + 18.dp, bottom = liquidBottomPadding() + 40.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        LiquidBackButton(onClick = { navController.navigateUp() })
                        Spacer(Modifier.weight(1f))
                        if (trailing != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                content = trailing,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(text = title, style = AudioGlassTokens.TitleStyle)
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            fontFamily = InterText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.60f),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    content()
                }
            }
        }
    }
}

@Composable
internal fun AudioGlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = LocalAudioGlassBackdrop.current
    val shape = RoundedCornerShape(24.dp)
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val tint = Color.White.copy(alpha = if (highlighted) 0.09f else 0.05f)
    val rim = if (highlighted) AudioGlassTokens.ActiveRim else AudioGlassTokens.SubtleRim

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.glassPressScale(press, 0.015f) else Modifier)
            .clip(shape)
            .liquidGlass(
                shape = shape,
                kind = if (highlighted) GlassKind.Clear else GlassKind.Regular,
                tint = tint,
                backdrop = backdrop,
                pressProgress = if (onClick != null) ({ press.value }) else null,
            )
            .border(if (highlighted) 1.25.dp else 1.dp, rim, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(padding),
        content = content,
    )
}

@Composable
internal fun AudioGlassSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = AudioGlassTokens.SectionTitleStyle,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
    }
}

@Composable
internal fun AudioGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val backdrop = LocalAudioGlassBackdrop.current
    val haptic = LocalHapticFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "glassSwitchThumb",
    )
    val trackFill by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(180),
        label = "glassSwitchTrack",
    )
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .liquidGlass(
                shape = CircleShape,
                kind = GlassKind.Clear,
                tint = trackFill,
                backdrop = backdrop,
                shadow = false,
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (checked) 0.56f else 0.16f),
                shape = CircleShape,
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .clip(CircleShape)
                .background(if (checked) Color.White else Color.White.copy(alpha = 0.65f)),
        )
    }
}

@Composable
internal fun AudioGlassToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingDot: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
    ) {
        if (leadingDot) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (checked) AudioGlassTokens.EmeraldGlow else Color.White.copy(alpha = 0.25f)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = InterText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.58f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AudioGlassSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
internal fun AudioGlassNavRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = InterText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun AudioGlassDivider() {
    Box(
        Modifier
            .padding(vertical = 8.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Color.White.copy(alpha = 0.12f)),
    )
}

@Composable
internal fun AudioGlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalAudioGlassBackdrop.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                kind = GlassKind.Regular,
                tint = Color.White.copy(alpha = 0.05f),
                backdrop = backdrop,
                shadow = false,
            )
            .border(1.dp, AudioGlassTokens.SubtleRim, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selectedIndex
            val fg by animateColorAsState(
                targetValue = if (active) Color.White else Color.White.copy(alpha = 0.62f),
                animationSpec = tween(160),
                label = "segFg",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (active) {
                            Modifier
                                .liquidGlass(
                                    shape = RoundedCornerShape(12.dp),
                                    kind = GlassKind.Clear,
                                    tint = Color.White.copy(alpha = 0.20f),
                                    backdrop = backdrop,
                                    shadow = false,
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = remember(index) { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (!active) {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(index)
                        }
                    },
            ) {
                Text(
                    text = label,
                    fontFamily = InterText,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
internal fun AudioGlassSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    centerZero: Boolean = false,
    accentColor: Color = Color.White,
    enabled: Boolean = true,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-4f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val currentOnChange by rememberUpdatedState(onValueChange)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }

    fun pushX(x: Float) {
        val f = (x / widthPx).coerceIn(0f, 1f)
        dragFraction = f
        currentOnChange(valueRange.start + span * f)
    }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                fontFamily = InterText,
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                fontFamily = InterText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = Color.White,
            )
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled, valueRange) {
                    if (enabled) {
                        detectTapGestures { offset -> pushX(offset.x) }
                    }
                }
                .pointerInput(enabled, valueRange) {
                    if (enabled) {
                        var current = fraction
                        detectHorizontalDragGestures(
                            onDragStart = { start ->
                                current = (start.x / widthPx).coerceIn(0f, 1f)
                                currentOnChange(valueRange.start + span * current)
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                current = (current + dragAmount / widthPx).coerceIn(0f, 1f)
                                currentOnChange(valueRange.start + span * current)
                            },
                        )
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val zeroFraction = ((0f - valueRange.start) / span).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
            )
            if (centerZero) {
                val left = minOf(zeroFraction, fraction)
                val right = maxOf(zeroFraction, fraction)
                val fillW = maxWidth * (right - left)
                Box(
                    Modifier
                        .offset(x = maxWidth * left)
                        .width(fillW)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.9f)),
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.9f)),
                )
            }
            val thumbOffset = (maxWidth - 18.dp).coerceAtLeast(0.dp) * fraction
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.5.dp, Color.Black.copy(alpha = 0.25f), CircleShape),
            )
        }
    }
}

internal data class GlassChipItem(
    val key: String,
    val label: String,
    val dot: Color? = null,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AudioGlassChipRow(
    chips: List<GlassChipItem>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: ((String) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val backdrop = LocalAudioGlassBackdrop.current
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        chips.forEach { chip ->
            val picked = chip.key == selectedKey
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .liquidGlass(
                        shape = CircleShape,
                        kind = if (picked) GlassKind.Clear else GlassKind.Regular,
                        tint = Color.White.copy(alpha = if (picked) 0.22f else 0.06f),
                        backdrop = backdrop,
                        shadow = false,
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (picked) 0.56f else 0.14f),
                        shape = CircleShape,
                    )
                    .combinedClickable(
                        interactionSource = remember(chip.key) { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(chip.key)
                        },
                        onLongClick = onLongPress?.let { cb ->
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                cb(chip.key)
                            }
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                if (chip.dot != null) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(chip.dot),
                    )
                }
                Text(
                    text = chip.label,
                    fontFamily = InterText,
                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.sp,
                    color = if (picked) Color.White else Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
internal fun AudioGlassActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val backdrop = LocalAudioGlassBackdrop.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .liquidGlass(
                shape = CircleShape,
                kind = if (emphasized) GlassKind.Clear else GlassKind.Regular,
                tint = Color.White.copy(alpha = if (emphasized) 0.20f else 0.07f),
                backdrop = backdrop,
                shadow = false,
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (emphasized) 0.52f else 0.16f),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontFamily = InterText,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = if (emphasized) 0.96f else 0.80f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun AudioGlassCollapsible(
    expanded: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(200)) + expandVertically(tween(240, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
internal fun rememberAcousticPulse(): Float {
    var phase by remember { mutableFloatStateOf(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { while (isActive) {
            val playing = System.nanoTime() - SoundFxEngine.lastAudioNanos < 250_000_000L
            if (playing) {
                delay(33L)
                val live = SoundFxEngine.liveLevel.coerceIn(0f, 1f)
                phase = (phase + 0.045f + live * 0.06f) % 62.83185f
            } else {
                // Idle pause: poll gently without churning 30fps recompositions/allocations.
                delay(160L)
            }
        } }
    }
    return phase
}

@Composable
internal fun PresetNameDialog(
    title: String,
    initial: String = "",
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Liquid.colors.raised(Color(0xFF16181D)),
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.85f),
        title = { Text(title, fontFamily = InterText, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Preset name",
                            fontFamily = InterText,
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.38f),
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 36) text = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = InterText,
                            fontSize = 14.sp,
                            color = Color.White,
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { onDelete(); onDismiss() }) {
                        Text("Delete", color = AudioGlassTokens.CoralRose)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    onConfirm(text.trim())
                    onDismiss()
                },
            ) {
                Text(confirmLabel, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
