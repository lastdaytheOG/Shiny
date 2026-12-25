package com.shiny.music.ui.liquid.settings.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.shiny.music.constants.CrossfadeCurveStyle
import com.shiny.music.constants.CrossfadeCurveStyleKey
import com.shiny.music.constants.CrossfadeDurationKey
import com.shiny.music.constants.CrossfadeEnabledKey
import com.shiny.music.constants.CrossfadeTransitionMode
import com.shiny.music.constants.CrossfadeTransitionModeKey
import com.shiny.music.eq.EqResponseCurve
import com.shiny.music.eq.ShinyEqPresets
import com.shiny.music.eq.fx.SoundFxEngine
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Settings › Audio: focused strictly on SHINY's three Liquid Glass audio tools —
 * Equaliser, Audio Effects, and Crossfade Transition.
 */
@Composable
fun AudioSettingsScreen(
    navController: NavController,
    eqViewModel: ShinyEqViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SoundFxEngine.init(context) }
    val eq by eqViewModel.eq.collectAsState()
    val eqPresets by eqViewModel.presets.collectAsState()
    val fxOn by SoundFxEngine.enabled.collectAsState()
    val fx by SoundFxEngine.settings.collectAsState()
    val transitionMode by rememberEnumPreference(CrossfadeTransitionModeKey, CrossfadeTransitionMode.Off)
    val legacyCrossfade by rememberPreference(CrossfadeEnabledKey, false)
    val crossfadeDuration by rememberPreference(CrossfadeDurationKey, 5f)
    val crossfadeCurve by rememberEnumPreference(CrossfadeCurveStyleKey, CrossfadeCurveStyle.EqualPower)

    val effectiveTransition = if (transitionMode == CrossfadeTransitionMode.Off && legacyCrossfade) {
        CrossfadeTransitionMode.Manual
    } else {
        transitionMode
    }

    val eqStatus = when {
        !eq.enabled -> "Off · Flat"
        eq.isFlat -> "On · Flat"
        else -> {
            val presetTitle = eq.presetId?.let { id ->
                ShinyEqPresets.BuiltIn.firstOrNull { it.id == id }?.name
                    ?: eqPresets.firstOrNull { it.id == id }?.name
            } ?: "Custom"
            "On · $presetTitle"
        }
    }

    val activeFxCount = buildList {
        if (fx.loudnessEnabled) add("Loudness")
        if (fx.spatialEnabled || fx.mono) add(if (fx.mono) "Mono" else "Spatial")
        if (fx.eightD) add("8D")
        if (fx.reverb) add("Reverb")
        if (abs(fx.speed - 1f) > 0.01f || abs(fx.pitchSemitones) > 0.05f) add("Speed")
    }
    val fxStatus = when {
        !fxOn || activeFxCount.isEmpty() -> "Off · Untouched signal"
        else -> "On · ${activeFxCount.joinToString(" · ")}"
    }

    val transitionStatus = when (effectiveTransition) {
        CrossfadeTransitionMode.Off -> "Off · Play tracks end to end"
        CrossfadeTransitionMode.Auto -> "Auto · Beat-matched, up to 8s"
        CrossfadeTransitionMode.Manual -> "Manual · ${crossfadeDuration.roundToInt()}s · ${crossfadeCurve.label}"
        CrossfadeTransitionMode.SmartBlend -> "Smart Blend · ${crossfadeDuration.roundToInt()}s · ${crossfadeCurve.label}"
    }

    val preferLossless by rememberPreference(com.shiny.music.playback.lossless.PreferLossless, false)
    val onlineLossless by rememberPreference(com.shiny.music.playback.lossless.OnlineLossless, false)
    AudioGlassPage(
        title = "Audio",
        subtitle = "Shape your sound",
        navController = navController,
    ) {
        AudioGlassCard(
            highlighted = preferLossless,
            padding = 16.dp,
            onClick = { navController.navigate("settings/player") },
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lossless audio", fontFamily = InterText, fontWeight = FontWeight.Bold,
                        fontSize = 19.sp, color = Color.White)
                    Text("Playback preferences and sources", fontFamily = InterText,
                        fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                }
                Text(when {
                    !preferLossless -> "Off  ›"
                    onlineLossless -> "Online  ›"
                    else -> "Local  ›"
                }, fontFamily = InterText, color = AudioGlassTokens.CyanGlow)
            }
        }
        Spacer(Modifier.height(14.dp))
        AudioFeatureCard(
            title = "Equaliser",
            subtitle = eqStatus,
            detail = "Parametric graph, 10-band graphic sliders & auto-headroom protection",
            active = eq.enabled,
            accent = AudioGlassTokens.CyanGlow,
            onClick = { navController.navigate("settings/equalizer") },
            visual = {
                MiniEqPreview(
                    active = eq.enabled,
                    bands = eq.nodes,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )

        Spacer(Modifier.height(14.dp))

        AudioFeatureCard(
            title = "Audio Effects",
            subtitle = fxStatus,
            detail = "8D orbit, room reverb, loudness punch, spatial crossfeed & speed",
            active = fxOn && activeFxCount.isNotEmpty(),
            accent = AudioGlassTokens.EmeraldGlow,
            onClick = { navController.navigate("settings/audio/effects") },
            visual = {
                MiniFxPreview(
                    active = fxOn && activeFxCount.isNotEmpty(),
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )

        Spacer(Modifier.height(14.dp))

        AudioFeatureCard(
            title = "Crossfade Transition",
            subtitle = transitionStatus,
            detail = "Smooth dual-deck track blending, overlap duration & curve shaping",
            active = effectiveTransition != CrossfadeTransitionMode.Off,
            accent = AudioGlassTokens.WarmAmber,
            onClick = { navController.navigate("settings/audio/transition") },
            visual = {
                MiniTransitionPreview(
                    active = effectiveTransition != CrossfadeTransitionMode.Off,
                    curve = crossfadeCurve,
                    overlapShare = when (effectiveTransition) {
                        CrossfadeTransitionMode.Off -> 0.05f
                        CrossfadeTransitionMode.Auto -> 0.34f
                        else -> (crossfadeDuration / 20f).coerceIn(0.15f, 0.72f)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
    }
}

@Composable
private fun AudioFeatureCard(
    title: String,
    subtitle: String,
    detail: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    visual: @Composable () -> Unit,
) {
    AudioGlassCard(
        highlighted = active,
        padding = 16.dp,
        onClick = onClick,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.42f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
        ) {
            visual()
        }

        Spacer(Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        fontFamily = InterText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 1.dp,
                                color = if (active) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.16f),
                                shape = CircleShape,
                            ),
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (active) accent else Color.White.copy(alpha = 0.30f)),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = InterText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (active) accent else Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = detail,
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = Color.White.copy(alpha = 0.52f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniEqPreview(
    active: Boolean,
    bands: List<com.shiny.music.eq.data.ParametricEQBand>,
    modifier: Modifier = Modifier,
) {
    val freqs = remember { EqResponseCurve.logSpaced(84) }
    val curve = remember { EqResponseCurve(freqs) }
    val response = remember(bands) { curve.response(bands) }
    Canvas(modifier) {
        val midY = size.height / 2f
        val scaleY = size.height * 0.36f / 12f
        drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())
        val stroke = Path()
        val fill = Path()
        for (i in freqs.indices) {
            val x = size.width * i / (freqs.size - 1)
            val y = (midY - (response[i].toFloat().coerceIn(-12f, 12f)) * scaleY * (if (active) 1f else 0.35f))
            if (i == 0) {
                stroke.moveTo(x, y)
                fill.moveTo(x, size.height)
                fill.lineTo(x, y)
            } else {
                stroke.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(size.width, size.height)
        fill.close()
        val tint = if (active) AudioGlassTokens.CyanGlow else Color.White
        drawPath(
            fill,
            Brush.verticalGradient(listOf(tint.copy(alpha = if (active) 0.24f else 0.08f), Color.Transparent)),
        )
        drawPath(
            stroke,
            tint.copy(alpha = if (active) 0.92f else 0.40f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun MiniFxPreview(active: Boolean, modifier: Modifier = Modifier) {
    val phase = rememberAcousticPulse()
    Canvas(modifier) {
        val bars = 32
        val gap = size.width / (bars + 2)
        val center = size.height / 2f
        val tint = if (active) AudioGlassTokens.EmeraldGlow else Color.White
        for (i in 0 until bars) {
            val env = 0.22f + 0.52f * abs(sin(phase + i * 0.34f)) * (0.45f + 0.55f * (1f - abs(i - bars / 2f) / (bars / 2f)))
            val h = size.height * 0.7f * (if (active) env else 0.18f + 0.08f * sin(i * 0.6f))
            val x = gap + i * gap
            drawRoundRect(
                color = tint.copy(alpha = if (active) 0.78f else 0.28f),
                topLeft = Offset(x, center - h / 2f),
                size = Size(gap * 0.56f, h),
                cornerRadius = CornerRadius(gap * 0.3f),
            )
        }
    }
}

@Composable
private fun MiniTransitionPreview(
    active: Boolean,
    curve: CrossfadeCurveStyle,
    overlapShare: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val pad = 16.dp.toPx()
        val w = size.width - pad * 2f
        val top = 16.dp.toPx()
        val bottom = size.height - 14.dp.toPx()
        val midX = pad + w * 0.5f
        val span = (w * overlapShare.coerceIn(0.12f, 0.72f))
        val blendStart = midX - span / 2f
        val blendEnd = midX + span / 2f

        val outPath = Path()
        val inPath = Path()
        val steps = 64
        for (i in 0..steps) {
            val x = pad + w * i / steps
            val p = ((x - blendStart) / (blendEnd - blendStart).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val (gOut, gIn) = when (curve) {
                CrossfadeCurveStyle.EqualPower -> cos(p * PI.toFloat() / 2f) to sin(p * PI.toFloat() / 2f)
                CrossfadeCurveStyle.SmoothDip -> (0.5f * (1f + cos(p * PI.toFloat()))) to (0.5f * (1f - cos(p * PI.toFloat())))
                CrossfadeCurveStyle.QuickDrop -> {
                    val o = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    val k = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                    cos(o * PI.toFloat() / 2f) to sin(k * PI.toFloat() / 2f)
                }
            }
            val yOut = bottom - (bottom - top) * (if (active) gOut else if (p < 0.5f) 1f else 0f)
            val yIn = bottom - (bottom - top) * (if (active) gIn else if (p >= 0.5f) 1f else 0f)
            if (i == 0) {
                outPath.moveTo(x, yOut)
                inPath.moveTo(x, yIn)
            } else {
                outPath.lineTo(x, yOut)
                inPath.lineTo(x, yIn)
            }
        }
        drawPath(
            outPath,
            Color.White.copy(alpha = if (active) 0.55f else 0.25f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            inPath,
            (if (active) AudioGlassTokens.WarmAmber else Color.White).copy(alpha = if (active) 0.94f else 0.40f),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
