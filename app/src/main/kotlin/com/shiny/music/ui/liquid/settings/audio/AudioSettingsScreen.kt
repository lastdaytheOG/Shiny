package com.shiny.music.ui.liquid.settings.audio

import com.shiny.music.ui.liquid.pollWhileVisible
import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.R
import com.shiny.music.constants.AudioNormalizationKey
import com.shiny.music.constants.AudioOffload
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.constants.PauseOnMute
import com.shiny.music.constants.ResumeOnBluetoothConnectKey
import com.shiny.music.constants.ShowPlaybackQualityKey
import com.shiny.music.constants.SkipSilenceInstantKey
import com.shiny.music.constants.SkipSilenceKey
import com.shiny.music.playback.lossless.AutoLossless
import com.shiny.music.playback.lossless.BitPerfectUsbKey
import com.shiny.music.playback.lossless.JioSaavnEnabledKey
import com.shiny.music.playback.lossless.MeteredLossless
import com.shiny.music.playback.lossless.OnlineLossless
import com.shiny.music.playback.lossless.PreferLossless
import com.shiny.music.ui.liquid.settings.rememberLosslessSourcesSummary
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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

@Composable
fun AudioSettingsScreen(navController: NavController) {
    AudioGlassPage(title = "Audio", navController = navController) {
        SoundTools(navController)
        AudioSection(stringResource(R.string.audio_section_quality)) { QualityRows(navController) }
        AudioSection(stringResource(R.string.audio_section_playback)) { SoundRows() }
        AudioSection(stringResource(R.string.audio_section_output)) { OutputRows() }
    }
}

@Composable
private fun AudioSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(20.dp))
    AudioGlassSectionHeader(title)
    AudioGlassCard(padding = 16.dp, content = content)
}

@Composable
private fun SoundTools(navController: NavController, eqViewModel: ShinyEqViewModel = hiltViewModel()) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SoundFxEngine.init(context) }
    val eq by eqViewModel.eq.collectAsState()
    val eqPresets by eqViewModel.presets.collectAsState()
    val fxOn by SoundFxEngine.enabled.collectAsState()
    val fx by SoundFxEngine.settings.collectAsState()
    val transition = rememberTransition()
    val crossfadeDuration by rememberPreference(CrossfadeDurationKey, 5f)
    val crossfadeCurve by rememberEnumPreference(CrossfadeCurveStyleKey, CrossfadeCurveStyle.EqualPower)

    val eqStatus = when {
        !eq.enabled -> "Off"
        eq.isFlat -> "Flat"
        else -> eq.presetId?.let { id ->
            ShinyEqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: eqPresets.firstOrNull { it.id == id }?.name
        } ?: "Custom"
    }
    val effects = buildList {
        if (fx.loudnessEnabled) add("Loudness")
        if (fx.spatialEnabled || fx.mono) add(if (fx.mono) "Mono" else "Spatial")
        if (fx.eightD) add("8D")
        if (fx.reverb) add("Reverb")
        if (abs(fx.speed - 1f) > 0.01f || abs(fx.pitchSemitones) > 0.05f) add("Speed")
    }
    val fxActive = fxOn && effects.isNotEmpty()
    val crossfading = transition != CrossfadeTransitionMode.Off

    AudioToolCard(
        title = "Equaliser",
        status = eqStatus,
        active = eq.enabled,
        accent = AudioGlassTokens.CyanGlow,
        visualHeight = 84.dp,
        onClick = { navController.navigate("settings/equalizer") },
    ) {
        MiniEqPreview(active = eq.enabled, bands = eq.nodes, modifier = Modifier.fillMaxSize())
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AudioToolCard(
            title = "Effects",
            status = if (fxActive) effects.joinToString(" · ") else "Off",
            active = fxActive,
            accent = AudioGlassTokens.EmeraldGlow,
            visualHeight = 64.dp,
            onClick = { navController.navigate("settings/audio/effects") },
            modifier = Modifier.weight(1f),
        ) {
            MiniFxPreview(active = fxActive, modifier = Modifier.fillMaxSize())
        }
        AudioToolCard(
            title = "Crossfade",
            status = when (transition) {
                CrossfadeTransitionMode.Off -> "Off"
                CrossfadeTransitionMode.Auto -> "Auto"
                CrossfadeTransitionMode.Manual -> "${crossfadeDuration.roundToInt()} s"
                CrossfadeTransitionMode.SmartBlend -> "Smart Blend · ${crossfadeDuration.roundToInt()} s"
            },
            active = crossfading,
            accent = AudioGlassTokens.WarmAmber,
            visualHeight = 64.dp,
            onClick = { navController.navigate("settings/audio/transition") },
            modifier = Modifier.weight(1f),
        ) {
            MiniTransitionPreview(
                active = crossfading,
                curve = crossfadeCurve,
                overlapShare = when (transition) {
                    CrossfadeTransitionMode.Off -> 0.05f
                    CrossfadeTransitionMode.Auto -> 0.34f
                    else -> (crossfadeDuration / 20f).coerceIn(0.15f, 0.72f)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun rememberTransition(): CrossfadeTransitionMode {
    val mode by rememberEnumPreference(CrossfadeTransitionModeKey, CrossfadeTransitionMode.Off)
    val legacy by rememberPreference(CrossfadeEnabledKey, false)
    return if (mode == CrossfadeTransitionMode.Off && legacy) CrossfadeTransitionMode.Manual else mode
}

@Composable
private fun QualityRows(navController: NavController) {
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    var preferLossless by rememberPreference(PreferLossless, false)
    var onlineLossless by rememberPreference(OnlineLossless, false)
    var autoLossless by rememberPreference(AutoLossless, true)
    var meteredLossless by rememberPreference(MeteredLossless, false)
    var jioSaavn by rememberPreference(JioSaavnEnabledKey, false)
    var showQuality by rememberPreference(ShowPlaybackQualityKey, true)

    AudioGlassToggleRow(
        title = stringResource(R.string.lossless_prefer_lossless),
        subtitle = stringResource(R.string.lossless_use_lossless_audio_when_available),
        checked = preferLossless,
        onCheckedChange = { preferLossless = it },
    )
    AudioGlassCollapsible(expanded = preferLossless) {
        AudioGlassDivider()
        AudioGlassToggleRow(
            title = stringResource(R.string.lossless_online_lossless),
            subtitle = stringResource(R.string.lossless_search_enabled_sources),
            checked = onlineLossless,
            onCheckedChange = { onlineLossless = it },
        )
    }
    AudioGlassCollapsible(expanded = preferLossless && onlineLossless) {
        AudioGlassDivider()
        AudioGlassNavRow(
            title = stringResource(R.string.lossless_lossless_sources),
            subtitle = rememberLosslessSourcesSummary(),
            onClick = { navController.navigate("settings/player/sources") },
        )
        AudioGlassDivider()
        AudioGlassToggleRow(
            title = stringResource(R.string.lossless_switch_automatically),
            subtitle = stringResource(R.string.lossless_keep_playing_while_a_match_is),
            checked = autoLossless,
            onCheckedChange = { autoLossless = it },
        )
        AudioGlassDivider()
        AudioGlassToggleRow(
            title = stringResource(R.string.lossless_allow_metered_networks),
            subtitle = stringResource(
                if (dataSaver) R.string.lossless_data_saver_pauses_online_flac else R.string.lossless_includes_mobile_data_and_metered_wi,
            ),
            checked = meteredLossless,
            enabled = !dataSaver,
            onCheckedChange = { meteredLossless = it },
        )
    }
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = stringResource(R.string.lossless_jiosaavn_320_kbps),
        subtitle = stringResource(
            if (dataSaver) R.string.lossless_data_saver_pauses_320_kbps_streaming else R.string.lossless_stream_matching_aac_320_kbps_when,
        ),
        checked = jioSaavn && !dataSaver,
        enabled = !dataSaver,
        onCheckedChange = { jioSaavn = it },
    )
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = stringResource(R.string.lossless_show_audio_quality),
        subtitle = stringResource(R.string.lossless_codec_and_quality_below_the_progress),
        checked = showQuality,
        onCheckedChange = { showQuality = it },
    )
}

@Composable
private fun SoundRows() {
    var normalization by rememberPreference(AudioNormalizationKey, true)
    var skipSilence by rememberPreference(SkipSilenceKey, false)
    var skipSilenceInstant by rememberPreference(SkipSilenceInstantKey, false)

    AudioGlassToggleRow(
        title = "Volume levelling",
        subtitle = "Even loudness across songs",
        checked = normalization,
        onCheckedChange = { normalization = it },
    )
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = "Skip silence",
        subtitle = "Jump over quiet gaps in a song",
        checked = skipSilence,
        onCheckedChange = { skipSilence = it },
    )
    AudioGlassCollapsible(expanded = skipSilence) {
        AudioGlassDivider()
        AudioGlassToggleRow(
            title = "Skip silence instantly",
            checked = skipSilenceInstant,
            onCheckedChange = { skipSilenceInstant = it },
        )
    }
}

@Composable
private fun OutputRows() {
    val context = LocalContext.current
    val service = LocalPlayerConnection.current?.service
    val crossfading = rememberTransition() != CrossfadeTransitionMode.Off
    val usbCapable = Build.VERSION.SDK_INT >= 34
    var bitPerfectUsb by rememberPreference(BitPerfectUsbKey, false)
    var offload by rememberPreference(AudioOffload, false)
    var resumeOnBluetooth by rememberPreference(ResumeOnBluetoothConnectKey, false)
    var pauseOnMute by rememberPreference(PauseOnMute, false)
    val usbLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val usbStatus by produceState(service?.usbBitPerfectStatus().orEmpty(), bitPerfectUsb, service, usbLifecycle) {
        usbLifecycle.pollWhileVisible(1_500L) {
            value = service?.usbBitPerfectStatus()
                ?: context.getString(if (usbCapable) R.string.usb_no_dac else R.string.usb_needs_android_14)
        }
    }

    AudioGlassToggleRow(
        title = stringResource(R.string.lossless_bit_perfect_usb_output),
        subtitle = usbStatus,
        checked = bitPerfectUsb,
        enabled = usbCapable,
        onCheckedChange = { bitPerfectUsb = it },
    )
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = "Audio offload",
        subtitle = if (crossfading) "Off during crossfade" else "Saves battery",
        checked = offload && !crossfading,
        enabled = !crossfading,
        onCheckedChange = { offload = it },
    )
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = "Resume when Bluetooth connects",
        checked = resumeOnBluetooth,
        onCheckedChange = { resumeOnBluetooth = it },
    )
    AudioGlassDivider()
    AudioGlassToggleRow(
        title = "Pause when muted",
        checked = pauseOnMute,
        onCheckedChange = { pauseOnMute = it },
    )
}

@Composable
private fun AudioToolCard(
    title: String,
    status: String,
    active: Boolean,
    accent: Color,
    visualHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    visual: @Composable () -> Unit,
) {
    AudioGlassCard(modifier = modifier, highlighted = active, padding = 14.dp, onClick = onClick) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(visualHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.42f)),
        ) {
            visual()
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            fontFamily = InterText,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = status,
            fontFamily = InterText,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = if (active) accent else Color.White.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
