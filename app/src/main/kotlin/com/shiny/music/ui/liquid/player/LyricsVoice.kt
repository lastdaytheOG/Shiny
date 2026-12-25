package com.shiny.music.ui.liquid.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.shiny.music.playback.VoiceMeter
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

internal class LyricsVoice {
    private var loud = Color.White

    fun tuneTo(accent: Color) {
        var tone = lerp(accent, Color.White, 0.2f)
        var steps = 0
        while (tone.luminance() < 0.42f && steps++ < 12) tone = lerp(tone, Color.White, 0.12f)
        loud = tone
    }

    private val reading = VoiceMeter.Reading()
    private var last = Double.NaN
    private var heat = 0f
    private var presence = 0f

    private fun advance(t: Double) {
        if (t == last) return
        val dt = if (last.isNaN() || abs(t - last) > 500) 16f else abs(t - last).toFloat()
        last = t
        val heard = VoiceMeter.read(reading)
        val target = if (heard) (reading.level * 0.75f + reading.brightness * 0.25f).coerceIn(0f, 1f) else heat
        heat += (target - heat) * (1f - exp(-dt / 110f))
        presence += ((if (heard) 1f else 0f) - presence) * (1f - exp(-dt / 250f))
    }

    fun ink(base: Color, line: LyricLineTiming, t: Double): Color {
        advance(t)
        val tail = 1f - smoothstep(((t - line.end) / GlowReleaseMs).toFloat().coerceIn(0f, 1f))
        val warmth = (heat * 24f).roundToInt() / 24f
        val weight = (0.85f * presence * tail * 16f).roundToInt() / 16f
        return if (weight <= 0f) base else lerp(base, loud, weight * warmth)
    }
}
