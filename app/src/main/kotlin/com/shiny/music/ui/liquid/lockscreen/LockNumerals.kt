package com.shiny.music.ui.liquid.lockscreen

import kotlin.math.max
import kotlin.math.min

internal sealed interface InkStep {
    data class Move(val x: Float, val y: Float) : InkStep
    data class Line(val x: Float, val y: Float) : InkStep
    data class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : InkStep
    data class Dot(val x: Float, val y: Float) : InkStep
}

internal data class Glyph(val width: Float, val steps: List<InkStep>)

internal data class NumeralLine(val width: Float, val height: Float, val stroke: Float, val glyphs: List<Pair<Float, Glyph>>)

private const val Bow = 0.5523f

private class Pen(private val corner: Float) {
    val steps = ArrayList<InkStep>()
    private var x = 0f
    private var y = 0f

    fun move(tx: Float, ty: Float) = apply { steps += InkStep.Move(tx, ty); at(tx, ty) }

    fun line(tx: Float, ty: Float) = apply {
        if (tx != x || ty != y) steps += InkStep.Line(tx, ty)
        at(tx, ty)
    }

    fun turn(cornerX: Float, cornerY: Float, tx: Float, ty: Float) = apply {
        val rx = kotlin.math.abs(tx - x)
        val ry = kotlin.math.abs(ty - y)
        val r = min(min(rx, ry), max(corner, 0.01f))
        val vertical = x == cornerX
        val inX = if (vertical) cornerX else cornerX + sign(x - cornerX) * r
        val inY = if (vertical) cornerY + sign(y - cornerY) * r else cornerY
        val outX = if (vertical) cornerX + sign(tx - cornerX) * r else cornerX
        val outY = if (vertical) cornerY else cornerY + sign(ty - cornerY) * r
        line(inX, inY)
        steps += InkStep.Curve(
            inX + (cornerX - inX) * Bow, inY + (cornerY - inY) * Bow,
            outX + (cornerX - outX) * Bow, outY + (cornerY - outY) * Bow,
            outX, outY,
        )
        at(outX, outY)
        line(tx, ty)
    }

    fun curve(x1: Float, y1: Float, x2: Float, y2: Float, tx: Float, ty: Float) = apply {
        steps += InkStep.Curve(x1, y1, x2, y2, tx, ty)
        at(tx, ty)
    }

    fun dot(tx: Float, ty: Float) = apply { steps += InkStep.Dot(tx, ty) }

    private fun at(tx: Float, ty: Float) {
        x = tx
        y = ty
    }

    private fun sign(v: Float) = if (v < 0f) -1f else 1f
}

internal object LockNumerals {
    const val BaseHeight = 100f
    const val BaseWidth = 54f

    fun line(text: String, stretch: Float, stroke: Float, roundness: Float): NumeralLine {
        val height = BaseHeight * stretch
        val gap = stroke * 1.2f + 8f
        var x = stroke / 2f
        val placed = text.map { c ->
            val glyph = glyph(c, BaseWidth, height, stroke, roundness)
            val at = x
            x += glyph.width + gap
            at to glyph
        }
        return NumeralLine((x - gap + stroke / 2f).coerceAtLeast(stroke), height + stroke, stroke, placed)
    }

    fun glyph(c: Char, w: Float, h: Float, stroke: Float, roundness: Float): Glyph {
        val top = stroke / 2f
        val bottom = top + h
        val half = w / 2f
        val corner = half * roundness.coerceIn(0.08f, 1f)
        val pen = Pen(corner)
        val middle = top + h * 0.47f
        when (c) {
            '0' -> pen.move(half, top).turn(w, top, w, top + h / 2f).turn(w, bottom, half, bottom)
                .turn(0f, bottom, 0f, top + h / 2f).turn(0f, top, half, top)
            '1' -> {
                val stem = w * 0.52f
                pen.move(w * 0.1f, top + w * 0.3f).curve(w * 0.26f, top + w * 0.25f, w * 0.42f, top + w * 0.14f, stem, top)
                    .line(stem, bottom)
                return Glyph(w * 0.56f, pen.steps)
            }
            '2' -> {
                val bend = top + min(h * 0.34f, w * 0.72f)
                val reach = min(h * 0.32f, w * 0.7f)
                pen.move(0f, top + half * 0.94f).turn(0f, top, half, top).turn(w, top, w, bend)
                pen.curve(w, bend + reach, 0f, bottom - reach, 0f, bottom).line(w, bottom)
            }
            '3' -> pen.move(0f, top + half * 0.8f).turn(0f, top, half, top).turn(w, top, w, (top + middle) / 2f)
                .turn(w, middle, half * 0.8f, middle).move(half * 0.8f, middle)
                .turn(w, middle, w, (middle + bottom) / 2f).turn(w, bottom, half, bottom)
                .turn(0f, bottom, 0f, bottom - half * 0.8f)
            '4' -> {
                val bar = bottom - h * 0.27f
                val stem = w * 0.78f
                pen.move(stem, bottom).line(stem, top).curve(stem - w * 0.2f, top + (bar - top) * 0.42f, w * 0.06f, bar - (bar - top) * 0.3f, 0f, bar)
                    .line(w * 1.04f, bar)
            }
            '5' -> {
                val shoulder = top + h * 0.4f
                pen.move(w * 0.94f, top).line(w * 0.08f, top).line(w * 0.02f, shoulder + h * 0.05f)
                    .curve(w * 0.16f, shoulder - h * 0.01f, w * 0.32f, shoulder - h * 0.02f, half, shoulder - h * 0.02f)
                    .turn(w, shoulder - h * 0.02f, w, (shoulder + bottom) / 2f)
                    .turn(w, bottom, half, bottom).turn(0f, bottom, 0f, bottom - half * 0.76f)
            }
            '6' -> {
                val bowl = top + h * 0.42f
                pen.move(w * 0.96f, top + half * 0.7f).turn(w * 0.96f, top, half, top).turn(0f, top, 0f, (bowl + bottom) / 2f)
                    .turn(0f, bottom, half, bottom).turn(w, bottom, w, (bowl + bottom) / 2f)
                    .turn(w, bowl, half, bowl).turn(0f, bowl, 0f, (bowl + bottom) / 2f)
            }
            '7' -> pen.move(0f, top).line(w, top)
                .curve(w * 0.72f, top + h * 0.34f, w * 0.36f, top + h * 0.6f, w * 0.3f, bottom)
            '8' -> {
                val inset = w * 0.05f
                pen.move(half, top).turn(w - inset, top, w - inset, (top + middle) / 2f).turn(w - inset, middle, half, middle)
                    .turn(inset, middle, inset, (top + middle) / 2f).turn(inset, top, half, top)
                    .move(half, middle).turn(w, middle, w, (middle + bottom) / 2f).turn(w, bottom, half, bottom)
                    .turn(0f, bottom, 0f, (middle + bottom) / 2f).turn(0f, middle, half, middle)
            }
            '9' -> {
                val bowl = bottom - h * 0.42f
                pen.move(w * 0.04f, bottom - half * 0.7f).turn(w * 0.04f, bottom, half, bottom).turn(w, bottom, w, (top + bowl) / 2f)
                    .turn(w, top, half, top).turn(0f, top, 0f, (top + bowl) / 2f)
                    .turn(0f, bowl, half, bowl).turn(w, bowl, w, (top + bowl) / 2f)
            }
            ':' -> {
                val spread = min(h * 0.17f, 26f)
                val centre = (top + bottom) / 2f
                pen.dot(0f, centre - spread).dot(0f, centre + spread)
                return Glyph(0f, pen.steps)
            }
            else -> return Glyph(w * 0.3f, emptyList())
        }
        return Glyph(w, pen.steps)
    }
}
