package com.shiny.music.playback.lossless

import androidx.annotation.StringRes
import com.shiny.music.R
import kotlin.math.roundToInt

enum class FlacStatus(@StringRes val explanation: Int) {
    Disabled(R.string.flac_status_disabled),
    LocalOnly(R.string.flac_status_local_only),
    DataSaver(R.string.flac_status_data_saver),
    Metered(R.string.flac_status_metered),
    Offline(R.string.flac_status_offline),
    Download(R.string.flac_status_download),
    Video(R.string.flac_status_video),
    Metadata(R.string.flac_status_metadata),
    Searching(R.string.flac_status_searching),
    Retrying(R.string.flac_status_retrying),
    Switching(R.string.flac_status_switching),
    SwitchFailed(R.string.flac_status_switch_failed),
    SwitchBuffering(R.string.flac_status_switch_buffering),
    SwitchSource(R.string.flac_status_switch_source),
    SwitchDecoder(R.string.flac_status_switch_decoder),
    SwitchSetup(R.string.flac_status_switch_setup),
    Ready(R.string.flac_status_ready),
    NoSources(R.string.flac_status_no_sources),
    AboveCeiling(R.string.flac_status_above_ceiling),
    NoMatch(R.string.flac_status_no_match),
    Busy(R.string.flac_status_busy),
    Timeout(R.string.flac_status_timeout),
    Unavailable(R.string.flac_status_unavailable),
    Invalid(R.string.flac_status_invalid),
    Interrupted(R.string.flac_status_interrupted),
    Expired(R.string.flac_status_expired),
}

data class PlaybackQuality(
    val id: String,
    val provider: String,
    val codec: String,
    val sampleRate: Int?,
    val bits: Int?,
    val bitrate: Int?,
    val estimated: Boolean,
    val channels: Int?,
    val size: Long?,
    val status: FlacStatus?,
    val lookupProvider: String? = null,
    val verified: Boolean = false,
    val online: Boolean = false,
    val skippedSources: List<String> = emptyList(),
) {
    val lossless get() = verified && (codec == "FLAC" || codec == "ALAC" || codec == "PCM")
    val rateLabel get() = sampleRate?.let { if (it % 1000 == 0) "${it / 1000} kHz" else "${it / 1000.0} kHz" }
    val bitrateLabel get() = bitrate?.let { (if (estimated) "≈" else "") + "${(it / 1000.0).roundToInt()} kbps" }
    val label get() = label("Hi-Res Lossless", "Lossless", "Checking…")

    fun label(hiRes: String, plain: String, checking: String) = when {
        lossless -> {
            val kind = if ((bits ?: 0) >= 24 && (sampleRate ?: 0) > 48000) hiRes else plain
            if (bits != null && rateLabel != null) "$kind · $bits/${rateLabel?.removeSuffix(" kHz")}" else kind
        }
        status == FlacStatus.Searching || status == FlacStatus.Retrying || status == FlacStatus.Switching -> "$codec · $checking"
        else -> listOfNotNull(codec, bitrateLabel ?: rateLabel).joinToString(" · ")
    }
}

internal fun streamCodec(mime: String): String = when (mime.lowercase()) {
    "audio/mp4a-latm", "audio/aac" -> "AAC"
    "audio/mpeg" -> "MP3"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/flac", "audio/x-flac" -> "FLAC"
    "audio/alac", "audio/x-alac" -> "ALAC"
    "audio/raw" -> "PCM"
    else -> mime.substringAfter('/').uppercase()
}

internal fun averageBitrate(bytes: Long?, durationMs: Long): Int? =
    if (bytes == null || bytes <= 0 || durationMs <= 0) null
    else (bytes * 8000.0 / durationMs).roundToInt().takeIf { it > 0 }

internal val FlacStatus.canReuseMatch get() = when (this) {
    FlacStatus.SwitchBuffering, FlacStatus.SwitchFailed, FlacStatus.SwitchDecoder, FlacStatus.SwitchSetup -> true
    else -> false
}

internal val FlacStatus.canSwitchAgain get() =
    this == FlacStatus.SwitchBuffering || this == FlacStatus.SwitchFailed || this == FlacStatus.SwitchSetup

internal class SwitchTries(private val limit: Int = 3) {
    private var song = ""
    private var used = 0

    fun spent(id: String) = song == id && used >= limit

    fun reset() {
        used = 0
    }

    fun failed(id: String, cost: Int = 1): Boolean {
        if (song != id) used = 0
        song = id
        used += cost
        return used < limit
    }
}

internal val FlacStatus.canRetry get() = canReuseMatch || this in setOf(
    FlacStatus.Timeout, FlacStatus.Invalid, FlacStatus.Busy, FlacStatus.Unavailable,
    FlacStatus.NoMatch, FlacStatus.Interrupted, FlacStatus.Expired, FlacStatus.SwitchSource,
)
