package com.shiny.music.ui.liquid.player

import com.shiny.music.ui.liquid.pollWhileVisible
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.shiny.music.R
import com.shiny.music.utils.rememberPreference
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.playback.lossless.FlacStatus
import com.shiny.music.playback.lossless.canRetry
import com.shiny.music.playback.lossless.canReuseMatch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.shiny.music.playback.lossless.PlaybackQuality
import com.shiny.music.playback.lossless.SaveState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioQualityIndicator(modifier: Modifier, style: TextStyle, tint: Color) {
    val showQuality by rememberPreference(com.shiny.music.constants.ShowPlaybackQualityKey, true)
    if (!showQuality) return
    val connection = LocalPlayerConnection.current ?: return
    val current by connection.mediaMetadata.collectAsState()
    val playing by connection.isPlaying.collectAsState()
    val live by connection.service.playbackQuality.collectAsState()
    val quality = live?.takeIf { it.id == current?.id } ?: return
    var expanded by remember(quality.id) { mutableStateOf(false) }
    val ink = if (quality.lossless) Color(0xFF79EBC4) else tint
    Box(modifier.clickable(onClickLabel = stringResource(R.string.lossless_signal_path)) { expanded = true }, contentAlignment = Alignment.Center) {
        Text(
            text = quality.label(stringResource(R.string.lossless_hires_label), stringResource(R.string.lossless_label), stringResource(R.string.lossless_checking)),
            color = ink,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.background(ink.copy(alpha = 0.12f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
    if (expanded) {
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            QualityDetails(quality, playing, retry = { connection.service.retryFlac(quality.id) },
                playNow = { connection.service.playPreparedFlacNow(quality.id) }) {
                connection.service.switchToPreparedFlac(quality.id)
            }
        }
    }
}

@Composable
internal fun QualityDetails(
    quality: PlaybackQuality,
    playing: Boolean,
    retry: () -> Unit,
    playNow: () -> Unit,
    switch: () -> Unit,
) {
    val service = LocalPlayerConnection.current?.service ?: return
    val downloads by service.losslessDownloads.states.collectAsState()
    val saved = downloads[quality.id]
    val outputMonitor = remember(service) {
        com.shiny.music.playback.output.AudioOutputMonitor(service)
    }
    val btSnapshot by remember(outputMonitor) {
        outputMonitor.snapshots(kotlinx.coroutines.flow.flowOf(null))
    }.collectAsState(initial = null)
    val btCodec = remember(btSnapshot) {
        val snap = btSnapshot ?: return@remember null
        val activeCodec = snap.links.firstOrNull { !it.codec.isNullOrBlank() }?.codec
        when {
            !activeCodec.isNullOrBlank() -> activeCodec
            !snap.canReadBluetooth -> service.getString(R.string.lossless_nearby_devices_needed_for_codec)
            else -> service.getString(R.string.lossless_codec_restricted_by_android)
        }
    }
    val pathLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val path by produceState(service.signalPath(quality.sampleRate, btCodec), quality, btCodec, pathLifecycle) {
        pathLifecycle.pollWhileVisible(1_000L) { value = service.signalPath(quality.sampleRate, btCodec) }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.lossless_signal_path), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        HorizontalDivider()
        QualityValue(stringResource(R.string.lossless_source), quality.provider)
        if (service.matchDesk.providers.any { it.hasCatalogue } || service.saavnDiscoveryEnabled) {
            key(quality.id) { RecordingFinder(quality.id) }
        }
        if (quality.lossless) {
            QualityValue(stringResource(R.string.lossless_verified), if (quality.online) stringResource(R.string.lossless_header_range_duration) else stringResource(R.string.lossless_header_duration))
        }
        QualityValue(stringResource(R.string.lossless_codec), if (quality.lossless) stringResource(R.string.lossless_lossless_2, quality.codec) else quality.codec)
        QualityValue(if (quality.estimated) stringResource(R.string.lossless_average_bitrate) else stringResource(R.string.lossless_bitrate), quality.bitrateLabel ?: stringResource(R.string.lossless_unavailable))
        quality.rateLabel?.let { QualityValue(stringResource(R.string.lossless_sample_rate), it) }
        quality.bits?.takeIf { it > 0 }?.let { QualityValue(stringResource(R.string.lossless_bit_depth), stringResource(R.string.lossless_bit, it)) }
        quality.channels?.let { QualityValue(stringResource(R.string.lossless_channels), when (it) { 1 -> stringResource(R.string.lossless_mono); 2 -> stringResource(R.string.lossless_stereo); else -> "$it" }) }
        quality.size?.takeIf { it > 0 }?.let { bytes ->
            QualityValue(stringResource(R.string.lossless_file_size), android.text.format.Formatter.formatFileSize(service, bytes))
        }
        HorizontalDivider()
        QualityValue(stringResource(R.string.lossless_shiny_dsp), path.effects)
        QualityValue(stringResource(R.string.lossless_output), path.output)
        QualityValue(stringResource(R.string.lossless_audiotrack), path.rate)
        if (quality.skippedSources.isNotEmpty()) {
            QualityValue(stringResource(R.string.lossless_skipped), quality.skippedSources.joinToString("\n"))
        }
        Text(stringResource(R.string.lossless_the_badge_describes_the_source_android),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (saved != null) Text(stringResource(when (saved) {
            SaveState.Saving -> R.string.lossless_saving
            SaveState.Saved -> R.string.lossless_saved
            SaveState.Failed -> R.string.lossless_save_failed
        }), style = MaterialTheme.typography.bodyMedium)
        if (service.canSaveFlac(quality.id) && saved != SaveState.Saving && saved != SaveState.Saved) {
            OutlinedButton(onClick = { service.saveFlac(quality.id) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lossless_download_lossless))
            }
        }
        quality.status?.let { status ->
            HorizontalDivider()
            quality.lookupProvider?.let { QualityValue(stringResource(R.string.lossless_flac_source), it) }
            val message = if (!playing && status == FlacStatus.Ready) stringResource(R.string.lossless_resume_playback_to_switch_to_flac)
                else stringResource(status.explanation)
            Text(message, style = MaterialTheme.typography.bodyMedium)
            if (status.canReuseMatch) {
                Text(stringResource(R.string.lossless_play_flac_now_keeps_your_position),
                    style = MaterialTheme.typography.bodyMedium)
                Button(onClick = playNow, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lossless_play_flac_now)) }
                if (status.canRetry) {
                    OutlinedButton(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lossless_retry_sync)) }
                }
            } else if (status.canRetry) {
                Button(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lossless_retry_flac)) }
            } else if (status == FlacStatus.Ready && playing) {
                Button(onClick = switch, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lossless_switch_to_flac)) }
            }
        }
    }
}

@Composable
private fun QualityValue(title: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1.6f))
    }
}
