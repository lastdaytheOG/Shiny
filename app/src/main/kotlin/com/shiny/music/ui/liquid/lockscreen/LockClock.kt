package com.shiny.music.ui.liquid.lockscreen

import android.app.AlarmManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.shiny.music.R
import com.shiny.music.ui.component.backdrop.backdrops.LayerBackdrop
import com.shiny.music.ui.component.backdrop.drawBackdrop
import com.shiny.music.ui.component.backdrop.effects.blur
import com.shiny.music.ui.component.backdrop.effects.colorControls
import com.shiny.music.ui.liquid.GlassSupported
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@Immutable
internal data class LockFacts(val time: String, val date: String, val battery: Int?, val alarm: String?) {
    fun line(look: LockScreenLook): String = buildList {
        if (look.date) add(date)
        if (look.battery && battery != null) add("$battery%")
        if (look.alarm && alarm != null) add("Alarm $alarm")
    }.joinToString("  ·  ")
}

internal fun readLockFacts(context: Context, look: LockScreenLook): LockFacts {
    val locale = Locale.getDefault()
    val full = when (look.hours) {
        LockHours.System -> DateFormat.is24HourFormat(context)
        LockHours.Twelve -> false
        LockHours.TwentyFour -> true
    }
    val clock = DateTimeFormatter.ofPattern(if (full) "HH:mm" else "h:mm", Locale.ENGLISH)
    val now = LocalDateTime.now()
    return LockFacts(
        time = now.format(clock),
        date = now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)),
        battery = if (!look.battery) null else context.getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 },
        alarm = if (!look.alarm) null else context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.let {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(it.triggerTime), ZoneId.systemDefault()).format(clock)
        },
    )
}

@Composable
internal fun rememberLockFacts(look: LockScreenLook, ticking: Boolean): LockFacts {
    val context = LocalContext.current
    var facts by remember(look.hours, look.battery, look.alarm) { mutableStateOf(readLockFacts(context, look)) }
    LaunchedEffect(ticking, look.hours, look.battery, look.alarm) {
        while (ticking) {
            facts = readLockFacts(context, look)
            delay(60_000L - System.currentTimeMillis() % 60_000L + 20L)
        }
    }
    return facts
}

private class ClockShape(val path: Path, val size: Size) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(path)
}

private fun strokedNumerals(text: String, look: LockScreenLook, unit: Float): ClockShape {
    val line = LockNumerals.line(text, look.stretch, look.weight, look.face.roundness)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = line.stroke * unit
        strokeCap = if (look.face == LockClockFace.Square) Paint.Cap.BUTT else Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val whole = android.graphics.Path().apply { fillType = android.graphics.Path.FillType.EVEN_ODD }
    for ((left, glyph) in line.glyphs) {
        val run = android.graphics.Path()
        val inked = android.graphics.Path()
        fun ink() {
            if (run.isEmpty) return
            val filled = android.graphics.Path()
            pen.getFillPath(run, filled)
            inked.op(filled, android.graphics.Path.Op.UNION)
            run.rewind()
        }
        for (step in glyph.steps) when (step) {
            is InkStep.Move -> {
                ink()
                run.moveTo((left + step.x) * unit, step.y * unit)
            }
            is InkStep.Line -> run.lineTo((left + step.x) * unit, step.y * unit)
            is InkStep.Curve -> run.cubicTo(
                (left + step.x1) * unit, step.y1 * unit, (left + step.x2) * unit, step.y2 * unit, (left + step.x) * unit, step.y * unit,
            )
            is InkStep.Dot -> {
                val r = line.stroke * unit * 0.62f
                val x = (left + step.x) * unit
                val y = step.y * unit
                val dot = android.graphics.Path()
                if (look.face == LockClockFace.Square) dot.addRect(x - r, y - r, x + r, y + r, android.graphics.Path.Direction.CW)
                else dot.addCircle(x, y, r, android.graphics.Path.Direction.CW)
                inked.op(dot, android.graphics.Path.Op.UNION)
            }
        }
        ink()
        whole.addPath(inked)
    }
    return ClockShape(whole.asComposePath(), Size(line.width * unit, line.height * unit))
}

private fun typesetNumerals(text: String, look: LockScreenLook, unit: Float, face: Typeface?): ClockShape {
    val range = LockScreenPrefs.WeightRange
    val weight = 100 + (800 * (look.weight - range.start) / (range.endInclusive - range.start)).toInt()
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        fontVariationSettings = "'wght' $weight, 'opsz' 32"
        fontFeatureSettings = "'tnum' 1"
        textSize = 138f * unit
        letterSpacing = -0.03f
    }
    val path = android.graphics.Path()
    pen.getTextPath(text, 0, text.length, 0f, 0f, path)
    path.op(android.graphics.Path(), android.graphics.Path.Op.UNION)
    val bounds = android.graphics.RectF()
    path.computeBounds(bounds, true)
    path.offset(-bounds.left, -bounds.top)
    return ClockShape(path.asComposePath(), Size(bounds.width(), bounds.height()))
}

@Composable
internal fun lockClockInk(look: LockScreenLook, cover: Color): Color =
    look.ink.color ?: if (cover.luminance() < 0.45f) lerp(cover, Color.White, 0.55f) else lerp(cover, Color.White, 0.2f)

@Composable
internal fun LockClock(
    time: String,
    look: LockScreenLook,
    ink: Color,
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    maxUnit: Dp = 1.12.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val typeface = remember(look.face) {
        if (look.face == LockClockFace.Classic) runCatching { ResourcesCompat.getFont(context, R.font.inter_variable) }.getOrNull() else null
    }
    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = time }, contentAlignment = Alignment.TopCenter) {
        val widest = LockNumerals.line("00:00", look.stretch, look.weight, look.face.roundness).width
        val unit = with(density) { minOf(constraints.maxWidth / widest, maxUnit.toPx()) }
        AnimatedContent(
            targetState = time,
            transitionSpec = { (fadeIn(tween(420)) togetherWith fadeOut(tween(320))).using(null) },
            contentAlignment = Alignment.TopCenter,
            label = "lockClock",
        ) { shown ->
            val shape = remember(shown, look.face, look.weight, look.stretch, unit, typeface) {
                if (look.face == LockClockFace.Classic) typesetNumerals(shown, look, unit, typeface) else strokedNumerals(shown, look, unit)
            }
            val size = with(density) { Modifier.size(shape.size.width.toDp(), shape.size.height.toDp()) }
            when (look.fill) {
                LockClockFill.Solid -> Spacer(
                    size.drawWithCache { onDrawBehind { drawPath(shape.path, ink.copy(alpha = 0.96f)) } },
                )
                LockClockFill.Outline -> Spacer(
                    size.drawWithCache {
                        val line = Stroke(1.7.dp.toPx())
                        onDrawBehind {
                            drawPath(shape.path, ink.copy(alpha = 0.08f))
                            drawPath(shape.path, ink.copy(alpha = 0.96f), style = line)
                        }
                    },
                )
                LockClockFill.Glass -> Box {
                    if (backdrop != null && GlassSupported) {
                        val scale = 0.5f
                        val soft = with(density) { 9.dp.toPx() } * scale
                        Spacer(
                            size.drawBackdrop(
                                backdrop = backdrop,
                                shape = { shape },
                                effects = {
                                    colorControls(brightness = 0.1f, saturation = 1.6f)
                                    blur(soft)
                                },
                                highlight = null,
                                shadow = null,
                                backdropScale = scale,
                                isolated = false,
                            ),
                        )
                    }
                    Spacer(size.glassInk(shape, ink))
                }
            }
        }
    }
}

private fun Modifier.glassInk(shape: ClockShape, ink: Color): Modifier = drawWithCache {
    val body = Brush.verticalGradient(
        0f to ink.copy(alpha = 0.62f),
        0.55f to ink.copy(alpha = 0.36f),
        1f to ink.copy(alpha = 0.5f),
    )
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.95f),
        0.42f to Color.White.copy(alpha = 0.18f),
        0.62f to Color.White.copy(alpha = 0.12f),
        1f to Color.White.copy(alpha = 0.7f),
        start = Offset.Zero,
        end = Offset(size.width * 0.35f, size.height),
    )
    val line = Stroke(2.2.dp.toPx())
    onDrawBehind {
        drawPath(shape.path, body)
        clipPath(shape.path) { drawPath(shape.path, rim, style = line) }
    }
}
