package com.shiny.music.ui.liquid.player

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
import com.shiny.music.utils.rememberPreference
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.playback.lossless.FlacStatus
import com.shiny.music.playback.lossless.canRetry
import com.shiny.music.playback.lossless.canReuseMatch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.shiny.music.playback.lossless.PlaybackQuality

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
    Box(modifier.clickable(onClickLabel = "Signal Path") { expanded = true }, contentAlignment = Alignment.Center) {
        Text(
            text = quality.label,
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
            !snap.canReadBluetooth -> "Nearby devices needed for codec"
            else -> "Codec restricted by Android"
        }
    }
    val path by produceState(service.signalPath(quality.sampleRate, btCodec), quality, btCodec) {
        while (true) {
            value = service.signalPath(quality.sampleRate, btCodec)
            kotlinx.coroutines.delay(1000)
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Signal Path", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        HorizontalDivider()
        QualityValue("Source", quality.provider)
        if (quality.lossless) {
            QualityValue("Verified", if (quality.online) "Header, range, duration" else "Header, duration")
        }
        QualityValue("Codec", if (quality.lossless) "${quality.codec} · Lossless" else quality.codec)
        QualityValue(if (quality.estimated) "Average bitrate" else "Bitrate", quality.bitrateLabel ?: "Unavailable")
        quality.rateLabel?.let { QualityValue("Sample rate", it) }
        quality.bits?.takeIf { it > 0 }?.let { QualityValue("Bit depth", "$it-bit") }
        quality.channels?.let { QualityValue("Channels", when (it) { 1 -> "Mono"; 2 -> "Stereo"; else -> "$it" }) }
        quality.size?.takeIf { it > 0 }?.let { bytes ->
            QualityValue("File size", android.text.format.Formatter.formatFileSize(service, bytes))
        }
        HorizontalDivider()
        QualityValue("Shiny DSP", path.effects)
        QualityValue("Output", path.output)
        QualityValue("AudioTrack", path.rate)
        if (quality.skippedSources.isNotEmpty()) {
            QualityValue("Skipped", quality.skippedSources.joinToString("\n"))
        }
        Text("The badge describes the source. Android may process or resample audio unless USB bit-perfect mode is active.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (saved != null) Text(saved, style = MaterialTheme.typography.bodyMedium)
        if (service.canSaveFlac(quality.id) && saved != "Saving…" && saved != "Saved in Downloads") {
            OutlinedButton(onClick = { service.saveFlac(quality.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("Download Lossless")
            }
        }
        quality.status?.let { status ->
            HorizontalDivider()
            quality.lookupProvider?.let { QualityValue("FLAC source", it) }
            val message = if (!playing && status == FlacStatus.Ready) "Resume playback to switch to FLAC."
                else status.explanation
            Text(message, style = MaterialTheme.typography.bodyMedium)
            if (status.canReuseMatch) {
                Text("Play FLAC now keeps your position but may pause briefly to buffer.",
                    style = MaterialTheme.typography.bodyMedium)
                Button(onClick = playNow, modifier = Modifier.fillMaxWidth()) { Text("Play FLAC now") }
                if (status.canRetry) {
                    OutlinedButton(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text("Retry sync") }
                }
            } else if (status.canRetry) {
                Button(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text("Retry FLAC") }
            } else if (status == FlacStatus.Ready && playing) {
                Button(onClick = switch, modifier = Modifier.fillMaxWidth()) { Text("Switch to FLAC") }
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
