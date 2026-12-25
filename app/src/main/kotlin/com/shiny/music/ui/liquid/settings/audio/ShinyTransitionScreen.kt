package com.shiny.music.ui.liquid.settings.audio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.shiny.music.constants.CrossfadeCurveStyle
import com.shiny.music.constants.CrossfadeCurveStyleKey
import com.shiny.music.constants.CrossfadeDurationKey
import com.shiny.music.constants.CrossfadeEnabledKey
import com.shiny.music.constants.CrossfadeGaplessKey
import com.shiny.music.constants.CrossfadeTransitionMode
import com.shiny.music.constants.CrossfadeTransitionModeKey
import com.shiny.music.ui.liquid.InterText
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val AutoDurationSec = 8f
private const val MinDurationSec = 1f
private const val MaxDurationSec = 20f

@Composable
fun ShinyTransitionScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storedMode by rememberEnumPreference(CrossfadeTransitionModeKey, CrossfadeTransitionMode.Off)
    val legacyEnabled by rememberPreference(CrossfadeEnabledKey, false)
    val durationSec by rememberPreference(CrossfadeDurationKey, AutoDurationSec)
    val curve by rememberEnumPreference(CrossfadeCurveStyleKey, CrossfadeCurveStyle.EqualPower)
    val gapless by rememberPreference(CrossfadeGaplessKey, true)

    val mode = if (storedMode == CrossfadeTransitionMode.Off && legacyEnabled) {
        CrossfadeTransitionMode.Manual
    } else {
        storedMode
    }

    fun pickMode(next: CrossfadeTransitionMode) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[CrossfadeTransitionModeKey] = next.name
                prefs[CrossfadeEnabledKey] = next != CrossfadeTransitionMode.Off
                if (next == CrossfadeTransitionMode.Auto) {
                    prefs[CrossfadeDurationKey] = AutoDurationSec
                }
            }
        }
    }

    fun setDuration(seconds: Float) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[CrossfadeDurationKey] = seconds.coerceIn(MinDurationSec, MaxDurationSec)
            }
        }
    }

    fun setCurve(next: CrossfadeCurveStyle) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[CrossfadeCurveStyleKey] = next.name
            }
        }
    }

    fun setGapless(keepGapless: Boolean) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[CrossfadeGaplessKey] = keepGapless
            }
        }
    }

    val effectiveDuration = when (mode) {
        CrossfadeTransitionMode.Off -> 0f
        CrossfadeTransitionMode.Auto -> AutoDurationSec
        CrossfadeTransitionMode.Manual, CrossfadeTransitionMode.SmartBlend -> durationSec.coerceIn(MinDurationSec, MaxDurationSec)
    }

    AudioGlassPage(
        title = "Crossfade Transition",
        subtitle = "Seamless track overlap & dual-deck fade shaping",
        navController = navController,
    ) {
        AudioGlassCard(highlighted = mode != CrossfadeTransitionMode.Off, padding = 14.dp) {
            TransitionEnvelopeStage(
                mode = mode,
                durationSec = effectiveDuration,
                curve = curve,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                Text(
                    text = when (mode) {
                        CrossfadeTransitionMode.Off -> "No overlap between songs"
                        CrossfadeTransitionMode.Auto -> "Beat-matched blend, up to 8s, timed to each song's outro"
                        CrossfadeTransitionMode.Manual -> "${effectiveDuration.roundToInt()}s overlap · ${curve.label}"
                        CrossfadeTransitionMode.SmartBlend -> "Smart Blend · ${effectiveDuration.roundToInt()}s · ${curve.label}"
                    },
                    fontFamily = InterText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (mode == CrossfadeTransitionMode.Off) Color.White.copy(alpha = 0.65f) else AudioGlassTokens.WarmAmber,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot("Track A", Color.White.copy(alpha = 0.65f))
                    LegendDot("Track B", AudioGlassTokens.WarmAmber)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        AudioGlassSectionHeader("TRANSITION MODE")

        TransitionOptionCard(
            title = "Off",
            description = "Play each song cleanly to the very end before the next begins",
            selected = mode == CrossfadeTransitionMode.Off,
            onClick = { pickMode(CrossfadeTransitionMode.Off) },
        )

        Spacer(Modifier.height(10.dp))

        TransitionOptionCard(
            title = "Auto Crossfade",
            description = "Balanced 5-second constant-power blend tuned for everyday playlists",
            selected = mode == CrossfadeTransitionMode.Auto,
            onClick = { pickMode(CrossfadeTransitionMode.Auto) },
        )

        Spacer(Modifier.height(10.dp))

        TransitionOptionCard(
            title = "Manual Crossfade",
            description = "Exact overlap duration (1–20s) and fade curve across every handover",
            selected = mode == CrossfadeTransitionMode.Manual,
            onClick = { pickMode(CrossfadeTransitionMode.Manual) },
        ) {
            DurationAndCurveControls(
                durationSec = effectiveDuration,
                curve = curve,
                onDuration = ::setDuration,
                onCurve = ::setCurve,
            )
        }

        Spacer(Modifier.height(10.dp))

        TransitionOptionCard(
            title = "Smart Blend",
            description = "Pre-buffers the incoming deck early and shapes both volume envelopes to prevent dips",
            selected = mode == CrossfadeTransitionMode.SmartBlend,
            onClick = { pickMode(CrossfadeTransitionMode.SmartBlend) },
        ) {
            DurationAndCurveControls(
                durationSec = effectiveDuration,
                curve = curve,
                onDuration = ::setDuration,
                onCurve = ::setCurve,
            )
        }

        AudioGlassCollapsible(expanded = mode != CrossfadeTransitionMode.Off) {
            Spacer(Modifier.height(14.dp))
            AudioGlassSectionHeader("ALBUM & ENGINE")
            AudioGlassCard(padding = 16.dp) {
                AudioGlassToggleRow(
                    title = "Keep album tracks gapless",
                    subtitle = "Skip crossfade between consecutive tracks from the same album",
                    checked = gapless,
                    onCheckedChange = ::setGapless,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Hardware Audio Offload automatically pauses while transitions are enabled so dual-player volume ramps remain synchronized.",
                    fontFamily = InterText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = Color.White.copy(alpha = 0.48f),
                )
            }
        }
    }
}

@Composable
private fun TransitionOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    expandedContent: (@Composable () -> Unit)? = null,
) {
    AudioGlassCard(
        highlighted = selected,
        padding = 16.dp,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (selected) AudioGlassTokens.WarmAmber else Color.White.copy(alpha = 0.22f)),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = InterText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    fontFamily = InterText,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = Color.White.copy(alpha = 0.58f),
                )
            }
        }
        if (expandedContent != null) {
            AudioGlassCollapsible(expanded = selected) {
                Spacer(Modifier.height(14.dp))
                expandedContent()
            }
        }
    }
}

@Composable
private fun DurationAndCurveControls(
    durationSec: Float,
    curve: CrossfadeCurveStyle,
    onDuration: (Float) -> Unit,
    onCurve: (CrossfadeCurveStyle) -> Unit,
) {
    AudioGlassSlider(
        label = "Overlap Length",
        valueText = "${durationSec.roundToInt()}s",
        value = durationSec.coerceIn(MinDurationSec, MaxDurationSec),
        onValueChange = { onDuration(it.roundToInt().toFloat()) },
        valueRange = MinDurationSec..MaxDurationSec,
        accentColor = AudioGlassTokens.WarmAmber,
    )
    Spacer(Modifier.height(10.dp))
    AudioGlassChipRow(
        chips = CrossfadeCurveStyle.entries.map { GlassChipItem(it.name, it.label) },
        selectedKey = curve.name,
        onSelect = { key -> onCurve(CrossfadeCurveStyle.valueOf(key)) },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = curve.blurb,
        fontFamily = InterText,
        fontSize = 12.sp,
        color = Color.White.copy(alpha = 0.55f),
    )
}

@Composable
private fun TransitionEnvelopeStage(
    mode: CrossfadeTransitionMode,
    durationSec: Float,
    curve: CrossfadeCurveStyle,
) {
    val active = mode != CrossfadeTransitionMode.Off
    val pulse = rememberAcousticPulse()
    val animatedShare by animateFloatAsState(
        targetValue = if (!active) 0.04f else (0.14f + 0.56f * ((durationSec - MinDurationSec) / (MaxDurationSec - MinDurationSec))),
        animationSpec = tween(320),
        label = "overlapShare",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(138.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
    ) {
        val outPath = remember { Path() }
        val inPath = remember { Path() }
        Canvas(Modifier.fillMaxSize()) {
            val padX = 18.dp.toPx()
            val top = 18.dp.toPx()
            val bottom = size.height - 16.dp.toPx()
            val usableW = size.width - padX * 2f
            val midX = padX + usableW * 0.5f
            val halfSpan = usableW * animatedShare / 2f
            val startX = midX - halfSpan
            val endX = midX + halfSpan

            if (active) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            AudioGlassTokens.WarmAmber.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                        startX = startX,
                        endX = endX,
                    ),
                    topLeft = Offset(startX, top),
                    size = androidx.compose.ui.geometry.Size((endX - startX).coerceAtLeast(1f), bottom - top),
                )
            }

            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            drawLine(Color.White.copy(alpha = 0.14f), Offset(midX, top), Offset(midX, bottom), 1.dp.toPx(), pathEffect = dash)

            outPath.reset()
            inPath.reset()
            val steps = 80
            for (i in 0..steps) {
                val x = padX + usableW * i / steps
                val p = ((x - startX) / (endX - startX).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val (gOut, gIn) = if (!active) {
                    (if (x < midX) 1f else 0f) to (if (x >= midX) 1f else 0f)
                } else {
                    when (curve) {
                        CrossfadeCurveStyle.EqualPower -> cos(p * PI.toFloat() / 2f) to sin(p * PI.toFloat() / 2f)
                        CrossfadeCurveStyle.SmoothDip -> (0.5f * (1f + cos(p * PI.toFloat()))) to (0.5f * (1f - cos(p * PI.toFloat())))
                        CrossfadeCurveStyle.QuickDrop -> {
                            val o = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            val k = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                            cos(o * PI.toFloat() / 2f) to sin(k * PI.toFloat() / 2f)
                        }
                    }
                }
                val yOut = bottom - (bottom - top) * gOut
                val yIn = bottom - (bottom - top) * gIn
                if (i == 0) {
                    outPath.moveTo(x, yOut)
                    inPath.moveTo(x, yIn)
                } else {
                    outPath.lineTo(x, yOut)
                    inPath.lineTo(x, yIn)
                }
            }
            drawPath(outPath, Color.White.copy(alpha = if (active) 0.62f else 0.30f), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
            drawPath(inPath, AudioGlassTokens.WarmAmber.copy(alpha = if (active) 0.96f else 0.35f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))

            if (active) {
                val sweep = (pulse * 0.22f) % 1f
                val px = startX + (endX - startX) * sweep
                drawCircle(AudioGlassTokens.WarmAmber, 4.dp.toPx(), Offset(px, bottom - (bottom - top) * sweep))
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            fontFamily = InterText,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.65f),
        )
    }
}
