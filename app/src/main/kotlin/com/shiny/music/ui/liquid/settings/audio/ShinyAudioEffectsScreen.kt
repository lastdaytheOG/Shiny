package com.shiny.music.ui.liquid.settings.audio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shiny.music.constants.AudioNormalizationKey
import com.shiny.music.eq.fx.EffectPreset
import com.shiny.music.eq.fx.ReverbPreset
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.eq.fx.SoundFxPreset
import com.shiny.music.eq.fx.SoundFxSettings
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun updateFx(transform: (SoundFxSettings) -> SoundFxSettings) {
    SoundFxEngine.update { transform(it).copy(preset = EffectPreset.Custom) }
}

@Composable
fun ShinyAudioEffectsScreen(navController: NavController) {
    val enabled by SoundFxEngine.enabled.collectAsState()
    val fx by SoundFxEngine.settings.collectAsState()
    val original by SoundFxEngine.original.collectAsState()
    val customPresets by SoundFxEngine.customPresets.collectAsState()
    val activeCustomId by SoundFxEngine.activeCustomPresetId.collectAsState()
    val inListenTogether = com.shiny.music.ui.liquid.together.LocalTogether.current
        ?.state?.collectAsState()?.value?.active == true
    var showSaveDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<SoundFxPreset?>(null) }

    DisposableEffect(Unit) {
        onDispose { SoundFxEngine.setOriginal(false) }
    }

    val pulse = rememberAcousticPulse()

    AudioGlassPage(
        title = "Audio Effects",
        subtitle = "Real-time acoustic processing & spatial staging",
        navController = navController,
    ) {
        AudioGlassCard(highlighted = enabled, padding = 16.dp) {
            AudioGlassToggleRow(
                title = "Master Audio FX",
                subtitle = if (enabled) "Processing active · ${fx.preset.label}" else "Bypassed · Changes turn processing on",
                checked = enabled,
                onCheckedChange = { SoundFxEngine.setEnabled(it) },
                leadingDot = true,
            )
            AudioGlassCollapsible(expanded = enabled) {
                Spacer(Modifier.height(12.dp))
                AudioGlassSegmented(
                    options = listOf("A · Original", "B · Processed"),
                    selectedIndex = if (original) 0 else 1,
                    onSelect = { SoundFxEngine.setOriginal(it == 0) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        val dim by animateFloatAsState(if (enabled) 1f else 0.56f, tween(220), label = "fxDim")
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }) {
            val activeCustom = activeCustomId?.let { id -> customPresets.firstOrNull { it.id == id } }
            AudioGlassSectionHeader("FX PRESETS") {
                AudioGlassActionPill("Reset", onClick = { SoundFxEngine.resetAll() })
                if (activeCustom != null) {
                    AudioGlassActionPill("Edit", onClick = { editingPreset = activeCustom })
                }
                AudioGlassActionPill("Save", emphasized = true, onClick = { showSaveDialog = true })
            }

            val presetChips = buildList {
                customPresets.forEach { add(GlassChipItem("user:${it.id}", it.name, dot = AudioGlassTokens.EmeraldGlow)) }
                EffectPreset.entries
                    .filter { it != EffectPreset.Custom || fx.preset == EffectPreset.Custom }
                    .forEach { add(GlassChipItem("builtin:${it.name}", it.label)) }
            }
            val selectedPresetKey = if (activeCustom != null) "user:${activeCustom.id}" else "builtin:${fx.preset.name}"
            AudioGlassChipRow(
                chips = presetChips,
                selectedKey = selectedPresetKey,
                onSelect = { key ->
                    when {
                        key.startsWith("user:") -> SoundFxEngine.applyCustomPreset(key.removePrefix("user:"))
                        key.startsWith("builtin:") -> {
                            val preset = EffectPreset.valueOf(key.removePrefix("builtin:"))
                            if (preset != EffectPreset.Custom) {
                                SoundFxEngine.update { preset.settings(it) }
                            }
                        }
                    }
                },
                onLongPress = { key ->
                    if (key.startsWith("user:")) {
                        customPresets.firstOrNull { it.id == key.removePrefix("user:") }?.let { editingPreset = it }
                    }
                },
            )

            Spacer(Modifier.height(16.dp))

            LoudnessFxCard(fx = fx, pulse = pulse)
            Spacer(Modifier.height(14.dp))
            SpatialCrossfeedCard(fx = fx, pulse = pulse)
            Spacer(Modifier.height(14.dp))
            EightDOrbitCard(fx = fx, pulse = pulse)
            Spacer(Modifier.height(14.dp))
            RoomReverbCard(fx = fx, pulse = pulse)
            Spacer(Modifier.height(14.dp))
            SpeedPitchToneCard(fx = fx, pulse = pulse, inListenTogether = inListenTogether)
        }
    }

    if (showSaveDialog) {
        PresetNameDialog(
            title = "Save FX preset",
            confirmLabel = "Save",
            onConfirm = SoundFxEngine::saveCustomPreset,
            onDismiss = { showSaveDialog = false },
        )
    }

    editingPreset?.let { preset ->
        PresetNameDialog(
            title = "Edit FX preset",
            initial = preset.name,
            confirmLabel = "Rename",
            onConfirm = { newName -> SoundFxEngine.renameCustomPreset(preset.id, newName) },
            onDelete = { SoundFxEngine.deleteCustomPreset(preset.id) },
            onDismiss = { editingPreset = null },
        )
    }
}

@Composable
private fun GlassFxCard(
    highlighted: Boolean,
    expanded: Boolean,
    picture: @Composable () -> Unit,
    header: @Composable ColumnScope.() -> Unit,
    options: @Composable ColumnScope.() -> Unit,
) {
    AudioGlassCard(highlighted = highlighted, padding = 14.dp) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(118.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
        ) {
            picture()
        }
        Spacer(Modifier.height(12.dp))
        header()
        AudioGlassCollapsible(expanded = expanded) {
            Spacer(Modifier.height(10.dp))
            options()
        }
    }
}

// ---- Loudness & Punch ---------------------------------------------------------------------------

private class LoudnessHistory {
    val values = FloatArray(48) { 0.14f }
    var head = 0
}

@Composable
private fun LoudnessFxCard(fx: SoundFxSettings, pulse: Float) {
    var normalize by rememberPreference(AudioNormalizationKey, true)
    val on by animateFloatAsState(if (fx.loudnessEnabled) 1f else 0f, tween(320), label = "loudnessOn")
    val history = remember { LoudnessHistory() }

    GlassFxCard(
        highlighted = fx.loudnessEnabled,
        expanded = fx.loudnessEnabled,
        picture = {
            val live = SoundFxEngine.liveLevel
            val level = if (live > 0.01f) live * 2.2f else 0.18f + 0.12f * sin(pulse * 1.8f) + 0.08f * sin(pulse * 4.1f + 1f)
            history.values[history.head] = level.coerceIn(0.02f, 1.35f)
            history.head = (history.head + 1) % history.values.size

            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val top = 14.dp.toPx()
                val bottom = h - 14.dp.toPx()
                fun yOf(db: Float) = bottom - ((db + 40f) / 40f).coerceIn(0f, 1f) * (bottom - top)
                val mid = (top + bottom) / 2f
                val threshold = -10f - 22f * fx.loudnessCompression
                val slope = 1f - 1f / (1f + 3f * fx.loudnessCompression)
                val makeup = if (fx.loudnessCompression > 0.01f) -threshold * slope * 0.45f else 0f
                val n = history.values.size
                val barW = (w - 24.dp.toPx()) / n

                for (k in 0 until n) {
                    val v = history.values[(history.head + k) % n]
                    val inDb = 20f * log10(max(v, 1e-4f))
                    val red = if (inDb > threshold) (threshold - inDb) * slope else 0f
                    val outDb = (inDb + (fx.loudnessBoostDb + makeup + red) * on).coerceAtMost(-0.5f)
                    val x = 12.dp.toPx() + k * barW
                    val inHalf = (bottom - yOf(min(inDb, 0f))) / 2f
                    val outHalf = (bottom - yOf(outDb)) / 2f
                    drawRoundRect(
                        Color.White.copy(alpha = 0.12f),
                        Offset(x, mid - inHalf),
                        Size(barW * 0.6f, inHalf * 2),
                        CornerRadius(barW * 0.3f),
                    )
                    val limited = on > 0.5f && outDb >= -0.6f
                    drawRoundRect(
                        if (limited) AudioGlassTokens.WarmAmber else AudioGlassTokens.EmeraldGlow.copy(alpha = 0.35f + 0.55f * on),
                        Offset(x, mid - outHalf),
                        Size(barW * 0.6f, outHalf * 2),
                        CornerRadius(barW * 0.3f),
                    )
                }
                val ceilHalf = (bottom - yOf(-0.5f)) / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                drawLine(Color.White.copy(alpha = 0.25f * on + 0.08f), Offset(10.dp.toPx(), mid - ceilHalf), Offset(w - 10.dp.toPx(), mid - ceilHalf), 1.dp.toPx(), pathEffect = dash)
                drawLine(Color.White.copy(alpha = 0.25f * on + 0.08f), Offset(10.dp.toPx(), mid + ceilHalf), Offset(w - 10.dp.toPx(), mid + ceilHalf), 1.dp.toPx(), pathEffect = dash)

                val gr = (-SoundFxEngine.loudnessReductionDb).coerceIn(0f, 12f) / 12f * on
                if (gr > 0.01f) {
                    drawRoundRect(
                        AudioGlassTokens.CoralRose,
                        Offset(w - 7.dp.toPx(), top),
                        Size(3.dp.toPx(), (bottom - top) * gr),
                        CornerRadius(2.dp.toPx()),
                    )
                }
            }
        },
        header = {
            AudioGlassToggleRow(
                title = "Loudness & Punch",
                subtitle = if (fx.loudnessEnabled) "+${String.format("%.1f", fx.loudnessBoostDb)} dB · ${(fx.loudnessCompression * 100).roundToInt()}% dynamics" else "Lift low-level detail under a clean limiter ceiling",
                checked = fx.loudnessEnabled,
                onCheckedChange = { on -> updateFx { it.copy(loudnessEnabled = on) } },
            )
            Spacer(Modifier.height(6.dp))
            AudioGlassToggleRow(
                title = "Volume levelling",
                subtitle = "Keep perceived loudness balanced across tracks",
                checked = normalize,
                onCheckedChange = { normalize = it },
            )
        },
        options = {
            val picked = when {
                fx.loudnessBoostDb == 2f && fx.loudnessCompression == 0.15f -> "gentle"
                fx.loudnessBoostDb == 4f && fx.loudnessCompression == 0.3f -> "punchy"
                fx.loudnessBoostDb == 3f && fx.loudnessCompression == 0.85f -> "night"
                fx.loudnessBoostDb == 9f && fx.loudnessCompression == 0.5f -> "max"
                else -> null
            }
            AudioGlassChipRow(
                chips = listOf(
                    GlassChipItem("gentle", "Gentle"),
                    GlassChipItem("punchy", "Punchy"),
                    GlassChipItem("night", "Night Mode"),
                    GlassChipItem("max", "Maximum"),
                ),
                selectedKey = picked,
                onSelect = { key ->
                    val (b, c) = when (key) {
                        "gentle" -> 2f to 0.15f
                        "night" -> 3f to 0.85f
                        "max" -> 9f to 0.5f
                        else -> 4f to 0.3f
                    }
                    updateFx { it.copy(loudnessBoostDb = b, loudnessCompression = c) }
                },
            )
            Spacer(Modifier.height(8.dp))
            AudioGlassSlider(
                label = "Boost",
                valueText = "+${String.format("%.1f", fx.loudnessBoostDb)} dB",
                value = fx.loudnessBoostDb,
                onValueChange = { v -> updateFx { it.copy(loudnessBoostDb = (v * 2).roundToInt() / 2f) } },
                valueRange = 0f..12f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
            AudioGlassSlider(
                label = "Compression",
                valueText = "${(fx.loudnessCompression * 100).roundToInt()}%",
                value = fx.loudnessCompression,
                onValueChange = { v -> updateFx { it.copy(loudnessCompression = (v * 100).roundToInt() / 100f) } },
                valueRange = 0f..1f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
        },
    )
}

// ---- Spatial & Crossfeed ------------------------------------------------------------------------

@Composable
private fun SpatialCrossfeedCard(fx: SoundFxSettings, pulse: Float) {
    val on by animateFloatAsState(if (fx.spatialEnabled) fx.spatialAmount else 0f, tween(340), label = "spatialOn")
    val speakers by animateFloatAsState(if (fx.spatialSpeakers) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = 260f), label = "spatialMode")
    val angle by animateFloatAsState(fx.spatialAngleDeg, spring(dampingRatio = 0.8f, stiffness = 180f), label = "spatialAngle")

    GlassFxCard(
        highlighted = fx.spatialEnabled || fx.mono,
        expanded = fx.spatialEnabled,
        picture = {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val head = Offset(w / 2f, h * 0.66f)
                val r = 16.dp.toPx()
                val earL = Offset(head.x - r, head.y)
                val earR = Offset(head.x + r, head.y)
                val level = SoundFxEngine.liveLevel.coerceIn(0f, 1f)

                drawCircle(Color.White.copy(alpha = 0.88f), r, head, style = Stroke(1.6.dp.toPx()))
                drawPath(
                    Path().apply {
                        moveTo(head.x - 4.dp.toPx(), head.y - r + 1.dp.toPx())
                        lineTo(head.x, head.y - r - 6.dp.toPx())
                        lineTo(head.x + 4.dp.toPx(), head.y - r + 1.dp.toPx())
                    },
                    Color.White.copy(alpha = 0.88f),
                    style = Stroke(1.6.dp.toPx()),
                )
                drawCircle(Color.White, 3.dp.toPx(), earL)
                drawCircle(Color.White, 3.dp.toPx(), earR)

                val inside = 1f - on
                if (inside > 0.01f) {
                    drawCircle(AudioGlassTokens.CyanGlow.copy(alpha = 0.7f * inside), (5f + 2f * level).dp.toPx(), Offset(head.x - r * 0.45f, head.y))
                    drawCircle(AudioGlassTokens.CoralRose.copy(alpha = 0.7f * inside), (5f + 2f * level).dp.toPx(), Offset(head.x + r * 0.45f, head.y))
                }

                val crossAmt = on * (1f - speakers)
                val spkAmt = on * speakers
                val ring = min(w * 0.34f, h * 0.54f)
                val rad = Math.toRadians(angle.toDouble())
                val spL = Offset(head.x - (sin(rad) * ring).toFloat(), head.y - (cos(rad) * ring).toFloat())
                val spR = Offset(head.x + (sin(rad) * ring).toFloat(), head.y - (cos(rad) * ring).toFloat())

                if (spkAmt > 0.01f) {
                    listOf(spL to AudioGlassTokens.CyanGlow, spR to AudioGlassTokens.CoralRose).forEachIndexed { side, (sp, color) ->
                        val near = if (side == 0) earL else earR
                        val far = if (side == 0) earR else earL
                        drawFlowLine(sp, near, color.copy(alpha = 0.85f * spkAmt), pulse, 1f)
                        drawFlowLine(sp, far, color.copy(alpha = 0.32f * spkAmt), pulse - 0.8f, 0.65f)
                        drawRoundRect(
                            color.copy(alpha = spkAmt),
                            Offset(sp.x - 6.dp.toPx(), sp.y - 8.dp.toPx()),
                            Size(12.dp.toPx(), 16.dp.toPx()),
                            CornerRadius(3.dp.toPx()),
                        )
                    }
                }
                if (crossAmt > 0.01f) {
                    val lift = r * 2.3f
                    val strength = (1f - (fx.spatialFeedDb - 1f) / 14f).coerceIn(0.2f, 1f)
                    listOf((earL to earR) to AudioGlassTokens.CyanGlow, (earR to earL) to AudioGlassTokens.CoralRose).forEach { (pair, color) ->
                        val (from, to) = pair
                        val p = Path().apply {
                            moveTo(from.x, from.y - 4.dp.toPx())
                            cubicTo(from.x, from.y - lift, to.x, to.y - lift, to.x, to.y - 4.dp.toPx())
                        }
                        drawPath(
                            p,
                            color.copy(alpha = 0.62f * crossAmt * strength),
                            style = Stroke(
                                1.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), -pulse * 12f),
                            ),
                        )
                    }
                    drawCircle(AudioGlassTokens.CyanGlow.copy(alpha = 0.8f * crossAmt), (5f + 2f * level).dp.toPx(), Offset(earL.x - 10.dp.toPx(), earL.y))
                    drawCircle(AudioGlassTokens.CoralRose.copy(alpha = 0.8f * crossAmt), (5f + 2f * level).dp.toPx(), Offset(earR.x + 10.dp.toPx(), earR.y))
                }
            }
        },
        header = {
            AudioGlassToggleRow(
                title = "Spatial & Crossfeed",
                subtitle = if (fx.spatialEnabled) {
                    "${if (fx.spatialSpeakers) "Virtual Speakers" else "Headphone Crossfeed"} · ${(fx.spatialAmount * 100).roundToInt()}%"
                } else {
                    "Acoustic room blend for natural out-of-head stereo imaging"
                },
                checked = fx.spatialEnabled,
                onCheckedChange = { on -> updateFx { it.copy(spatialEnabled = on) } },
            )
            Spacer(Modifier.height(6.dp))
            AudioGlassToggleRow(
                title = "Mono downmix",
                subtitle = "Combine left & right evenly to both ears",
                checked = fx.mono,
                onCheckedChange = { m -> updateFx { it.copy(mono = m) } },
            )
        },
        options = {
            if (fx.spatialEnabled) {
                AudioGlassSegmented(
                    options = listOf("Headphone Crossfeed", "Virtual Speakers"),
                    selectedIndex = if (fx.spatialSpeakers) 1 else 0,
                    onSelect = { idx -> updateFx { it.copy(spatialSpeakers = idx == 1) } },
                )
                Spacer(Modifier.height(10.dp))
                AudioGlassSlider(
                    label = "Blend Amount",
                    valueText = "${(fx.spatialAmount * 100).roundToInt()}%",
                    value = fx.spatialAmount,
                    onValueChange = { a -> updateFx { it.copy(spatialAmount = (a * 100).roundToInt() / 100f) } },
                    valueRange = 0f..1f,
                    accentColor = AudioGlassTokens.CyanGlow,
                )
                AudioGlassSlider(
                    label = "Crossfeed Level",
                    valueText = "${String.format("%.1f", fx.spatialFeedDb)} dB",
                    value = fx.spatialFeedDb,
                    onValueChange = { f -> updateFx { it.copy(spatialFeedDb = (f * 2).roundToInt() / 2f) } },
                    valueRange = 1f..15f,
                    accentColor = AudioGlassTokens.CyanGlow,
                )
                AudioGlassSlider(
                    label = "Head-Shadow Cutoff",
                    valueText = "${fx.spatialCutoffHz.roundToInt()} Hz",
                    value = fx.spatialCutoffHz,
                    onValueChange = { c -> updateFx { it.copy(spatialCutoffHz = (c / 25f).roundToInt() * 25f) } },
                    valueRange = 300f..1200f,
                    accentColor = AudioGlassTokens.CyanGlow,
                )
                AudioGlassSlider(
                    label = "Speaker Angle",
                    valueText = "${fx.spatialAngleDeg.roundToInt()}°",
                    value = fx.spatialAngleDeg,
                    onValueChange = { deg -> updateFx { it.copy(spatialAngleDeg = deg.roundToInt().toFloat()) } },
                    valueRange = 15f..60f,
                    accentColor = AudioGlassTokens.CyanGlow,
                )
            }
        },
    )
}

// ---- 8D Orbit -----------------------------------------------------------------------------------

@Composable
private fun EightDOrbitCard(fx: SoundFxSettings, pulse: Float) {
    val active by animateFloatAsState(if (fx.eightD) fx.eightDIntensity else 0f, tween(340), label = "eightDOn")
    GlassFxCard(
        highlighted = fx.eightD,
        expanded = fx.eightD,
        picture = {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val rx = size.width * 0.30f
                val ry = size.height * 0.34f
                drawOval(
                    Color.White.copy(alpha = 0.12f + 0.16f * active),
                    Offset(center.x - rx, center.y - ry),
                    Size(rx * 2, ry * 2),
                    style = Stroke(1.2.dp.toPx()),
                )
                drawCircle(Color.White.copy(alpha = 0.65f), 8.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
                val theta = if (fx.eightD) pulse * (0.45f + fx.rotationHz * 3.5f) else -0.4f
                val orb = Offset(center.x + sin(theta) * rx, center.y - cos(theta) * ry)
                val behindFactor = (1f - 0.3f * fx.depth * max(0f, -cos(theta))).coerceIn(0.4f, 1f)
                val orbColor = AudioGlassTokens.CyanGlow.copy(alpha = (0.3f + 0.7f * active) * behindFactor)
                drawLine(orbColor.copy(alpha = 0.3f), center, orb, 1.5.dp.toPx())
                drawCircle(orbColor.copy(alpha = 0.25f), 15.dp.toPx(), orb)
                drawCircle(orbColor, 7.dp.toPx(), orb)
            }
        },
        header = {
            AudioGlassToggleRow(
                title = "8D Orbit",
                subtitle = if (fx.eightD) "${String.format("%.2f", fx.rotationHz)} Hz · ${(fx.eightDIntensity * 100).roundToInt()}% orbit" else "Psychoacoustic rotation around your head",
                checked = fx.eightD,
                onCheckedChange = { on -> updateFx { it.copy(eightD = on) } },
            )
        },
        options = {
            AudioGlassSlider(
                label = "Orbit Speed",
                valueText = "${String.format("%.2f", fx.rotationHz)} Hz",
                value = fx.rotationHz,
                onValueChange = { r -> updateFx { it.copy(rotationHz = (r * 100).roundToInt() / 100f) } },
                valueRange = 0.04f..0.45f,
                accentColor = AudioGlassTokens.CyanGlow,
            )
            AudioGlassSlider(
                label = "Intensity",
                valueText = "${(fx.eightDIntensity * 100).roundToInt()}%",
                value = fx.eightDIntensity,
                onValueChange = { v -> updateFx { it.copy(eightDIntensity = (v * 100).roundToInt() / 100f) } },
                valueRange = 0f..1f,
                accentColor = AudioGlassTokens.CyanGlow,
            )
            AudioGlassSlider(
                label = "Behind Depth",
                valueText = "${(fx.depth * 100).roundToInt()}%",
                value = fx.depth,
                onValueChange = { d -> updateFx { it.copy(depth = (d * 100).roundToInt() / 100f) } },
                valueRange = 0f..1f,
                accentColor = AudioGlassTokens.CyanGlow,
            )
            AudioGlassSlider(
                label = "Stereo Width",
                valueText = "${(fx.stereoWidth * 100).roundToInt()}%",
                value = fx.stereoWidth,
                onValueChange = { w -> updateFx { it.copy(stereoWidth = (w * 20).roundToInt() / 20f) } },
                valueRange = 0f..2f,
                accentColor = AudioGlassTokens.CyanGlow,
            )
        },
    )
}

// ---- Room Reverb --------------------------------------------------------------------------------

@Composable
private fun RoomReverbCard(fx: SoundFxSettings, pulse: Float) {
    val on by animateFloatAsState(if (fx.reverb) 1f else 0f, tween(340), label = "reverbOn")
    GlassFxCard(
        highlighted = fx.reverb,
        expanded = fx.reverb,
        picture = {
            Canvas(Modifier.fillMaxSize()) {
                val padX = 20.dp.toPx()
                val bottom = size.height - 16.dp.toPx()
                val top = 16.dp.toPx()
                val reflections = 24
                val usableW = size.width - padX * 2f
                val decayFactor = (0.3f + fx.reverbDecay * 0.7f)
                val step = usableW / reflections
                for (i in 0 until reflections) {
                    val t = i.toFloat() / (reflections - 1)
                    val delayGap = (fx.reverbPreDelayMs / 100f).coerceIn(0f, 0.25f)
                    val env = if (t < delayGap && i > 0) 0.12f else kotlin.math.exp(-t * (4.2f - 2.6f * decayFactor))
                    val flutter = 0.78f + 0.22f * abs(sin(pulse * 1.4f + i * 0.9f))
                    val h = (bottom - top) * env * flutter * (0.35f + 0.65f * on)
                    val x = padX + i * step
                    drawLine(
                        color = if (i == 0) Color.White else AudioGlassTokens.EmeraldGlow.copy(alpha = 0.28f + 0.62f * on * env),
                        start = Offset(x, bottom),
                        end = Offset(x, bottom - h),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
        header = {
            AudioGlassToggleRow(
                title = "Room Reverb",
                subtitle = if (fx.reverb) "${fx.reverbPreset.label} · ${(fx.reverbAmount * 100).roundToInt()}% send" else "Acoustic reflections & stereo space",
                checked = fx.reverb,
                onCheckedChange = { r -> updateFx { it.copy(reverb = r) } },
            )
        },
        options = {
            AudioGlassChipRow(
                chips = ReverbPreset.entries.map { GlassChipItem(it.name, it.label) },
                selectedKey = fx.reverbPreset.name,
                onSelect = { name ->
                    val room = ReverbPreset.valueOf(name)
                    updateFx {
                        it.copy(
                            reverb = true,
                            reverbPreset = room,
                            reverbDecay = room.decay,
                            reverbPreDelayMs = room.preDelayMs,
                        )
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            AudioGlassSlider(
                label = "Room Send",
                valueText = "${(fx.reverbAmount * 100).roundToInt()}%",
                value = fx.reverbAmount,
                onValueChange = { v -> updateFx { it.copy(reverbAmount = (v * 100).roundToInt() / 100f) } },
                valueRange = 0f..1f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
            AudioGlassSlider(
                label = "Decay Time",
                valueText = "${(fx.reverbDecay * 100).roundToInt()}%",
                value = fx.reverbDecay,
                onValueChange = { v -> updateFx { it.copy(reverbDecay = (v * 100).roundToInt() / 100f) } },
                valueRange = 0.1f..0.98f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
            AudioGlassSlider(
                label = "Pre-Delay",
                valueText = "${fx.reverbPreDelayMs.roundToInt()} ms",
                value = fx.reverbPreDelayMs,
                onValueChange = { ms -> updateFx { it.copy(reverbPreDelayMs = ms.roundToInt().toFloat()) } },
                valueRange = 0f..120f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
            AudioGlassSlider(
                label = "Wet / Dry Mix",
                valueText = "${(fx.reverbMix * 100).roundToInt()}%",
                value = fx.reverbMix,
                onValueChange = { m -> updateFx { it.copy(reverbMix = (m * 100).roundToInt() / 100f) } },
                valueRange = 0.05f..0.9f,
                accentColor = AudioGlassTokens.EmeraldGlow,
            )
        },
    )
}

// ---- Speed, Pitch & Tone ------------------------------------------------------------------------

@Composable
private fun SpeedPitchToneCard(
    fx: SoundFxSettings,
    pulse: Float,
    inListenTogether: Boolean,
) {
    val modified = abs(fx.speed - 1f) > 0.01f || abs(fx.pitchSemitones) > 0.05f || fx.bassDb != 0f || fx.clarityDb != 0f
    val path = remember { Path() }
    GlassFxCard(
        highlighted = modified,
        expanded = true,
        picture = {
            Canvas(Modifier.fillMaxSize()) {
                val midY = size.height / 2f
                path.reset()
                val freq = 3.5f * fx.speed.coerceIn(0.35f, 1.8f)
                val steps = 80
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = size.width * t
                    val env = sin(t * PI.toFloat())
                    val y = midY + sin(t * PI.toFloat() * 2f * freq - pulse * fx.speed) * (size.height * 0.30f * env)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())
                drawPath(
                    path,
                    if (modified) AudioGlassTokens.WarmAmber else Color.White.copy(alpha = 0.52f),
                    style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        },
        header = {
            Text(
                text = "Speed, Pitch & Tone",
                fontFamily = InterText,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                fontSize = 16.sp,
                color = Color.White,
            )
            Text(
                text = if (inListenTogether) {
                    "Playback speed follows host during Listen Together"
                } else {
                    "${String.format("%.2f×", fx.speed)} speed · ${if (fx.preservePitch) "Key locked" else "Vinyl pitch"}"
                },
                fontFamily = InterText,
                fontSize = 12.5.sp,
                color = Color.White.copy(alpha = 0.56f),
            )
        },
        options = {
            if (!inListenTogether) {
                val quickKey = when {
                    abs(fx.speed - 1f) < 0.01f -> "normal"
                    abs(fx.speed - 0.85f) < 0.01f -> "slowed"
                    abs(fx.speed - 0.60f) < 0.01f -> "ultra"
                    abs(fx.speed - 1.20f) < 0.01f -> "nightcore"
                    else -> null
                }
                AudioGlassChipRow(
                    chips = listOf(
                        GlassChipItem("normal", "1.00× Normal"),
                        GlassChipItem("slowed", "Slowed"),
                        GlassChipItem("ultra", "Ultra Slowed"),
                        GlassChipItem("nightcore", "Nightcore"),
                    ),
                    selectedKey = quickKey,
                    onSelect = { key ->
                        val nextSpeed = when (key) {
                            "slowed" -> 0.85f
                            "ultra" -> 0.60f
                            "nightcore" -> 1.20f
                            else -> 1f
                        }
                        updateFx { it.copy(speed = nextSpeed) }
                    },
                )
                Spacer(Modifier.height(8.dp))
                AudioGlassSlider(
                    label = "Playback Speed",
                    valueText = String.format("%.2f×", fx.speed),
                    value = fx.speed.coerceIn(0.45f, 1.5f),
                    onValueChange = { v -> updateFx { it.copy(speed = (v * 100).roundToInt() / 100f) } },
                    valueRange = 0.45f..1.5f,
                    accentColor = AudioGlassTokens.WarmAmber,
                )
            }
            AudioGlassToggleRow(
                title = "Preserve Pitch",
                subtitle = if (fx.preservePitch) "Keep original vocal key when speed changes" else "Classic tape/vinyl pitch coupled to speed",
                checked = fx.preservePitch,
                onCheckedChange = { p -> updateFx { it.copy(preservePitch = p) } },
            )
            if (fx.preservePitch) {
                AudioGlassSlider(
                    label = "Pitch Shift",
                    valueText = "${if (fx.pitchSemitones > 0.05f) "+" else ""}${String.format("%.1f", fx.pitchSemitones)} st",
                    value = fx.pitchSemitones,
                    onValueChange = { s -> updateFx { it.copy(pitchSemitones = (s * 2).roundToInt() / 2f) } },
                    valueRange = -12f..12f,
                    centerZero = true,
                    accentColor = AudioGlassTokens.WarmAmber,
                )
            }
            AudioGlassSlider(
                label = "Bass Trim",
                valueText = "${if (fx.bassDb > 0.05f) "+" else ""}${String.format("%.1f", fx.bassDb)} dB",
                value = fx.bassDb,
                onValueChange = { b -> updateFx { it.copy(bassDb = (b * 2).roundToInt() / 2f) } },
                valueRange = -12f..12f,
                centerZero = true,
                accentColor = AudioGlassTokens.WarmAmber,
            )
            AudioGlassSlider(
                label = "Clarity Shelf",
                valueText = "${if (fx.clarityDb > 0.05f) "+" else ""}${String.format("%.1f", fx.clarityDb)} dB",
                value = fx.clarityDb,
                onValueChange = { c -> updateFx { it.copy(clarityDb = (c * 2).roundToInt() / 2f) } },
                valueRange = -12f..12f,
                centerZero = true,
                accentColor = AudioGlassTokens.WarmAmber,
            )
        },
    )
}

private fun DrawScope.drawFlowLine(from: Offset, to: Offset, color: Color, phase: Float, weight: Float) {
    drawLine(color.copy(alpha = color.alpha * 0.35f), from, to, 1.2.dp.toPx() * weight)
    for (k in 0 until 3) {
        val p = ((phase * 0.35f + k / 3f) % 1f)
        drawCircle(color, 2.2.dp.toPx() * weight, Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p))
    }
}
